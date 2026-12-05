package org.idv.bursiyer.service;

import org.idv.bursiyer.domain.Member;
import org.idv.bursiyer.domain.MemberTransaction;
import org.idv.bursiyer.domain.MemberTransactionType;
import org.idv.bursiyer.repository.MemberRepository;
import org.idv.bursiyer.repository.MemberTransactionRepository;
import org.idv.bursiyer.repository.SystemSettingRepository;
import org.idv.bursiyer.web.dto.AccrualResult;
import org.idv.bursiyer.web.dto.CollectionRequest;
import org.idv.bursiyer.web.dto.MemberRequest;
import org.idv.bursiyer.web.dto.MemberSummaryResponse;
import org.idv.bursiyer.web.dto.MemberTransactionResponse;
import org.idv.bursiyer.domain.SystemSetting;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Bağışçı carileri: aylık burs (taahhüt adedi × burs tutarı) ve aidat tahakkuku, elle tahsilat, döküm.
 * Tahakkuk idempotenttir: aynı ay için ikinci kez çalışsa da tekrar kayıt oluşmaz.
 */
@Service
public class MemberAccountService {

    static final String SCHOLARSHIP_AMOUNT_KEY = "monthly_scholarship_amount";
    static final String SCHOLARSHIP_MONTHS_KEY = "member_scholarship_months";
    static final BigDecimal DEFAULT_SCHOLARSHIP_AMOUNT = new BigDecimal("3000");
    /** Burs yılı 10 aydır: Ekim–Temmuz. Aidat takvim yılı boyunca, 12 ay. */
    static final int SCHOLARSHIP_MONTH_COUNT = 10;
    static final int DUES_MONTH_COUNT = 12;
    static final Set<Integer> DEFAULT_SCHOLARSHIP_MONTHS = Set.of(10, 11, 12, 1, 2, 3, 4, 5, 6, 7);

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final String[] MONTHS = {
            "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
            "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"
    };

    private final MemberRepository memberRepository;
    private final MemberTransactionRepository transactionRepository;
    private final SystemSettingRepository settingRepository;
    private final CurrentUserService currentUserService;

    public MemberAccountService(
            MemberRepository memberRepository,
            MemberTransactionRepository transactionRepository,
            SystemSettingRepository settingRepository,
            CurrentUserService currentUserService
    ) {
        this.memberRepository = memberRepository;
        this.transactionRepository = transactionRepository;
        this.settingRepository = settingRepository;
        this.currentUserService = currentUserService;
    }

    // ---------------------------------------------------------------- listeler

    @Transactional(readOnly = true)
    public List<MemberSummaryResponse> listMembers() {
        Map<Long, List<MemberTransaction>> byMember = transactionRepository.findAllWithMember().stream()
                .collect(Collectors.groupingBy(t -> t.getMember().getId()));
        BigDecimal unit = scholarshipAmount();
        return memberRepository.findAllByOrderByFullNameAsc().stream()
                .map(member -> summarize(member, byMember.getOrDefault(member.getId(), List.of()), unit))
                .toList();
    }

    @Transactional(readOnly = true)
    public MemberSummaryResponse getMember(Long memberId) {
        Member member = requireMember(memberId);
        return summarize(member, transactionRepository.findLedger(memberId), scholarshipAmount());
    }

    @Transactional(readOnly = true)
    public List<MemberTransactionResponse> ledger(Long memberId) {
        requireMember(memberId);
        BigDecimal balance = BigDecimal.ZERO;
        List<MemberTransactionResponse> rows = new ArrayList<>();
        for (MemberTransaction t : transactionRepository.findLedger(memberId)) {
            balance = balance.add(t.signedAmount());
            boolean debit = t.getType().isAccrual();
            rows.add(new MemberTransactionResponse(
                    t.getId(),
                    t.getType(),
                    t.getType().label(),
                    t.getPeriodYear(),
                    t.getPeriodMonth(),
                    t.getTransactionDate(),
                    t.getDescription(),
                    debit ? t.getAmount() : null,
                    debit ? null : t.getAmount(),
                    balance,
                    t.getCreatedBy()
            ));
        }
        return rows;
    }

    // ---------------------------------------------------------------- bağışçı kaydı

    @Transactional
    public MemberSummaryResponse createMember(MemberRequest request) {
        Member member = new Member();
        apply(member, request, true);
        memberRepository.findFirstByFullNameIgnoreCase(member.getFullName()).ifPresent(existing -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu isimde bir bağışçı zaten var");
        });
        Member saved = memberRepository.save(member);
        accrueMember(saved, currentPeriod(), scholarshipAmount(), scholarshipMonths());
        return getMember(saved.getId());
    }

    @Transactional
    public MemberSummaryResponse updateMember(Long memberId, MemberRequest request) {
        Member member = requireMember(memberId);
        apply(member, request, false);
        memberRepository.findFirstByFullNameIgnoreCase(member.getFullName())
                .filter(other -> !other.getId().equals(member.getId()))
                .ifPresent(other -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Bu isimde başka bir bağışçı var");
                });
        Member saved = memberRepository.save(member);
        if (saved.isActive()) {
            accrueMember(saved, currentPeriod(), scholarshipAmount(), scholarshipMonths());
        }
        return getMember(saved.getId());
    }

    /** Excel içe aktarma için: isimle bulur, yoksa oluşturur. Tahakkuk çalıştırmaz. */
    @Transactional
    public boolean upsertFromImport(String fullName, int pledged, BigDecimal dues, String followUpBy, YearMonth start) {
        String name = PersonNames.titleCase(fullName.trim());
        Member member = memberRepository.findFirstByFullNameIgnoreCase(name).orElse(null);
        boolean created = member == null;
        if (created) {
            member = new Member();
            member.setFullName(name);
            member.setAccrualStart(start.atDay(1));
        }
        member.setPledgedScholarships(pledged);
        member.setMonthlyDues(dues.setScale(2, RoundingMode.HALF_UP));
        member.setFollowUpBy(blankToNull(followUpBy));
        memberRepository.save(member);
        return created;
    }

    // ---------------------------------------------------------------- tahakkuk

    /** Bütün aktif bağışçılar için, başlangıç ayından verilen aya kadar eksik tahakkukları oluşturur. */
    @Transactional
    public synchronized AccrualResult accrueThrough(YearMonth through) {
        BigDecimal unit = scholarshipAmount();
        Set<Integer> months = scholarshipMonths();
        int created = 0;
        for (Member member : memberRepository.findByActiveTrue()) {
            created += accrueMember(member, through, unit, months);
        }
        return new AccrualResult(created, formatPeriod(through));
    }

    @Transactional
    public AccrualResult accrueCurrentMonth() {
        return accrueThrough(currentPeriod());
    }

    private int accrueMember(Member member, YearMonth through, BigDecimal unit, Set<Integer> scholarshipMonths) {
        if (!member.isActive()) {
            return 0;
        }
        Set<Integer> bursDone = new HashSet<>(
                transactionRepository.findAccruedPeriods(member.getId(), MemberTransactionType.BURS_TAHAKKUK));
        Set<Integer> aidatDone = new HashSet<>(
                transactionRepository.findAccruedPeriods(member.getId(), MemberTransactionType.AIDAT_TAHAKKUK));
        BigDecimal monthlyScholarship = unit.multiply(BigDecimal.valueOf(member.getPledgedScholarships()));

        List<MemberTransaction> toSave = new ArrayList<>();
        for (YearMonth period : periodsBetween(YearMonth.from(member.getAccrualStart()), through)) {
            int key = period.getYear() * 100 + period.getMonthValue();
            if (member.getPledgedScholarships() > 0
                    && scholarshipMonths.contains(period.getMonthValue())
                    && !bursDone.contains(key)) {
                toSave.add(accrual(member, MemberTransactionType.BURS_TAHAKKUK, period, monthlyScholarship,
                        formatPeriod(period) + " burs (" + member.getPledgedScholarships() + " × " + money(unit) + ")"));
            }
            if (member.getMonthlyDues().signum() > 0 && !aidatDone.contains(key)) {
                toSave.add(accrual(member, MemberTransactionType.AIDAT_TAHAKKUK, period, member.getMonthlyDues(),
                        formatPeriod(period) + " aidat"));
            }
        }
        transactionRepository.saveAll(toSave);
        return toSave.size();
    }

    private static MemberTransaction accrual(
            Member member, MemberTransactionType type, YearMonth period, BigDecimal amount, String description) {
        MemberTransaction t = new MemberTransaction();
        t.setMember(member);
        t.setType(type);
        t.setPeriodYear(period.getYear());
        t.setPeriodMonth(period.getMonthValue());
        t.setTransactionDate(period.atDay(1));
        t.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        t.setDescription(description);
        t.setCreatedBy("Otomatik tahakkuk");
        return t;
    }

    /** start ile through dahil arasındaki aylar; start, through'dan sonraysa boş. */
    static List<YearMonth> periodsBetween(YearMonth start, YearMonth through) {
        List<YearMonth> periods = new ArrayList<>();
        for (YearMonth p = start; !p.isAfter(through); p = p.plusMonths(1)) {
            periods.add(p);
        }
        return periods;
    }

    // ---------------------------------------------------------------- tahsilat

    @Transactional
    public MemberSummaryResponse addCollection(Long memberId, CollectionRequest request) {
        Member member = requireMember(memberId);
        if (request == null || request.amount() == null || request.amount().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahsilat tutarı sıfırdan büyük olmalı");
        }
        if (request.amount().compareTo(new BigDecimal("100000000")) >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahsilat tutarı çok büyük");
        }
        LocalDate date = request.transactionDate() != null ? request.transactionDate() : LocalDate.now(ISTANBUL);
        String description = blankToNull(request.description());
        if (description != null && description.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Açıklama en fazla 500 karakter olabilir");
        }
        MemberTransactionType type = collectionType(request.kind());

        MemberTransaction t = new MemberTransaction();
        t.setMember(member);
        t.setType(type);
        t.setTransactionDate(date);
        t.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        t.setDescription(description != null ? description : type.label());
        t.setCreatedBy(currentUserService.currentEvaluator().name());
        transactionRepository.save(t);
        return getMember(memberId);
    }

    /** Yanlış girilen tahsilatı siler. Tahakkuklar silinemez. */
    @Transactional
    public MemberSummaryResponse deleteCollection(Long transactionId) {
        MemberTransaction t = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hareket bulunamadı"));
        if (t.getType().isAccrual()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Yalnızca tahsilat kayıtları silinebilir");
        }
        Long memberId = t.getMember().getId();
        transactionRepository.delete(t);
        return getMember(memberId);
    }

    // ---------------------------------------------------------------- yardımcılar

    Member requireMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bağışçı bulunamadı"));
    }

    private MemberSummaryResponse summarize(Member member, List<MemberTransaction> transactions, BigDecimal unit) {
        BigDecimal bursAccrued = BigDecimal.ZERO;
        BigDecimal aidatAccrued = BigDecimal.ZERO;
        BigDecimal bursCollected = BigDecimal.ZERO;
        BigDecimal aidatCollected = BigDecimal.ZERO;
        BigDecimal otherCollected = BigDecimal.ZERO;
        for (MemberTransaction t : transactions) {
            switch (t.getType()) {
                case BURS_TAHAKKUK -> bursAccrued = bursAccrued.add(t.getAmount());
                case AIDAT_TAHAKKUK -> aidatAccrued = aidatAccrued.add(t.getAmount());
                case BURS_TAHSILAT -> bursCollected = bursCollected.add(t.getAmount());
                case AIDAT_TAHSILAT -> aidatCollected = aidatCollected.add(t.getAmount());
                case TAHSILAT -> otherCollected = otherCollected.add(t.getAmount());
            }
        }
        BigDecimal accrued = bursAccrued.add(aidatAccrued);
        BigDecimal collected = bursCollected.add(aidatCollected).add(otherCollected);
        BigDecimal unitAmount = unit.setScale(2, RoundingMode.HALF_UP);
        BigDecimal annualScholarship = annualScholarshipGross(member.getPledgedScholarships(), unitAmount)
                .subtract(bursCollected);
        BigDecimal annualDues = annualDuesGross(member.getMonthlyDues()).subtract(aidatCollected);
        BigDecimal grandTotal = annualScholarship.add(annualDues).subtract(otherCollected);
        return new MemberSummaryResponse(
                member.getId(),
                member.getFullName(),
                member.getPledgedScholarships(),
                unitAmount.multiply(BigDecimal.valueOf(member.getPledgedScholarships())).setScale(2, RoundingMode.HALF_UP),
                member.getMonthlyDues(),
                member.getFollowUpBy(),
                YearMonth.from(member.getAccrualStart()).toString(),
                member.isActive(),
                member.getNote(),
                accrued,
                collected,
                accrued.subtract(collected),
                bursAccrued.subtract(bursCollected),
                aidatAccrued.subtract(aidatCollected),
                unitAmount,
                annualScholarship,
                annualDues,
                grandTotal
        );
    }

    /** Yıllık burs taahhüdü: aylık burs adedi × aylık burs tutarı × 10. */
    static BigDecimal annualScholarshipGross(int count, BigDecimal unitAmount) {
        return unitAmount.multiply(BigDecimal.valueOf(count))
                .multiply(BigDecimal.valueOf(SCHOLARSHIP_MONTH_COUNT))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Yıllık aidat taahhüdü: aylık aidat × 12. */
    static BigDecimal annualDuesGross(BigDecimal monthlyDues) {
        return monthlyDues.multiply(BigDecimal.valueOf(DUES_MONTH_COUNT)).setScale(2, RoundingMode.HALF_UP);
    }

    static MemberTransactionType collectionType(String kind) {
        if (kind == null || kind.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahsilatın aidat mı burs mu olduğunu seçin");
        }
        return switch (kind.trim().toUpperCase(Locale.ROOT)) {
            case "BURS" -> MemberTransactionType.BURS_TAHSILAT;
            case "AIDAT" -> MemberTransactionType.AIDAT_TAHSILAT;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahsilat türü burs veya aidat olmalı");
        };
    }

    private void apply(Member member, MemberRequest request, boolean creating) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "İstek boş");
        }
        String name = blankToNull(request.fullName());
        if (name == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ad soyad zorunlu");
        }
        if (name.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ad soyad en fazla 255 karakter olabilir");
        }
        int pledged = request.pledgedScholarships() == null ? 0 : request.pledgedScholarships();
        if (pledged < 0 || pledged > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Burs adedi geçersiz");
        }
        BigDecimal dues = request.monthlyDues() == null ? BigDecimal.ZERO : request.monthlyDues();
        if (dues.signum() < 0 || dues.compareTo(new BigDecimal("100000000")) >= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aylık aidat geçersiz");
        }
        String followUp = blankToNull(request.followUpBy());
        if (followUp != null && followUp.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Takip eden en fazla 100 karakter olabilir");
        }

        member.setFullName(PersonNames.titleCase(name));
        member.setPledgedScholarships(pledged);
        member.setMonthlyDues(dues.setScale(2, RoundingMode.HALF_UP));
        member.setFollowUpBy(followUp);
        member.setNote(blankToNull(request.note()));
        if (request.active() != null) {
            member.setActive(request.active());
        }
        if (request.accrualStart() != null && !request.accrualStart().isBlank()) {
            member.setAccrualStart(parsePeriod(request.accrualStart()).atDay(1));
        } else if (creating) {
            member.setAccrualStart(currentPeriod().atDay(1));
        }
    }

    public static YearMonth parsePeriod(String value) {
        try {
            YearMonth period = YearMonth.parse(value.trim());
            if (period.getYear() < 2000 || period.getYear() > 2100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahakkuk başlangıç ayı geçersiz");
            }
            return period;
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tahakkuk başlangıç ayı yyyy-MM olmalı");
        }
    }

    public static YearMonth currentPeriod() {
        return YearMonth.now(ISTANBUL);
    }

    BigDecimal scholarshipAmount() {
        return settingRepository.findById(SCHOLARSHIP_AMOUNT_KEY)
                .map(SystemSetting::getSettingValue)
                .map(String::trim)
                .filter(value -> value.matches("\\d+(\\.\\d+)?"))
                .map(BigDecimal::new)
                .orElse(DEFAULT_SCHOLARSHIP_AMOUNT);
    }

    Set<Integer> scholarshipMonths() {
        return settingRepository.findById(SCHOLARSHIP_MONTHS_KEY)
                .map(SystemSetting::getSettingValue)
                .map(MemberAccountService::parseMonths)
                .filter(months -> !months.isEmpty())
                .orElse(DEFAULT_SCHOLARSHIP_MONTHS);
    }

    static Set<Integer> parseMonths(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(part -> part.matches("\\d{1,2}"))
                .map(Integer::parseInt)
                .filter(month -> month >= 1 && month <= 12)
                .collect(Collectors.toSet());
    }

    static String formatPeriod(YearMonth period) {
        return MONTHS[period.getMonthValue() - 1] + " " + period.getYear();
    }

    static String money(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(TR);
        format.setMaximumFractionDigits(2);
        return format.format(amount) + " TL";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
