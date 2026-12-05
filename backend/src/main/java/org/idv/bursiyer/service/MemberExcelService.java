package org.idv.bursiyer.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.idv.bursiyer.web.dto.MemberImportResult;
import org.idv.bursiyer.web.dto.MemberSummaryResponse;
import org.idv.bursiyer.web.dto.MemberTransactionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bağışçı listesi içe aktarma ("AİDAT VE BURS TABLOSU" biçimi) ve cari dökümü dışa aktarma.
 * Sütunlar başlık satırındaki metinden bulunur; bulunamazsa tablodaki sıra (B, C, E, I) kullanılır.
 */
@Service
public class MemberExcelService {

    private static final Locale TR = Locale.forLanguageTag("tr");

    private final ExcelService excelService;
    private final MemberAccountService accountService;

    public MemberExcelService(ExcelService excelService, MemberAccountService accountService) {
        this.excelService = excelService;
        this.accountService = accountService;
    }

    // ---------------------------------------------------------------- içe aktarma

    public MemberImportResult importMembers(MultipartFile file, YearMonth accrualStart, boolean runAccrual) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Excel dosyası seçin");
        }
        int created = 0;
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            Columns columns = findColumns(sheet);
            for (int r = columns.headerRow + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                String name = excelService.readCell(row, columns.name);
                if (name.isBlank()) {
                    continue;
                }
                if (name.toUpperCase(TR).contains("TOPLAM")) {
                    skipped++;
                    continue;
                }
                try {
                    int pledged = readNumber(row, columns.pledged).intValue();
                    BigDecimal dues = readNumber(row, columns.dues);
                    String followUp = columns.followUp < 0 ? null : excelService.readCell(row, columns.followUp);
                    if (pledged < 0 || dues.signum() < 0) {
                        throw new IllegalArgumentException("negatif değer");
                    }
                    if (accountService.upsertFromImport(name, pledged, dues, followUp, accrualStart)) {
                        created++;
                    } else {
                        updated++;
                    }
                } catch (RuntimeException exception) {
                    skipped++;
                    // Kişisel veriyi hata mesajına koymamak için yalnızca satır numarası yazılır.
                    errors.add("Satır " + (r + 1) + ": burs adedi veya aidat okunamadı");
                }
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Excel dosyası okunamadı");
        }

        if (runAccrual) {
            accountService.accrueCurrentMonth();
        }
        return new MemberImportResult(created, updated, skipped, errors);
    }

    private record Columns(int headerRow, int name, int pledged, int dues, int followUp) {}

    private Columns findColumns(Sheet sheet) {
        for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 10); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            int name = -1;
            int pledged = -1;
            int dues = -1;
            int followUp = -1;
            for (int c = 0; c < row.getLastCellNum(); c++) {
                String header = excelService.readCell(row, c).toUpperCase(TR);
                if (header.contains("ADI SOYADI") || header.equals("AD SOYAD")) {
                    name = c;
                } else if (header.contains("AİDAT/AY") || header.contains("AIDAT/AY") || header.contains("AYLIK AİDAT")) {
                    dues = c;
                } else if (header.contains("KİM ARASIN") || header.contains("TAKİP")) {
                    followUp = c;
                } else if (pledged < 0 && header.contains("BURS")
                        && (header.contains("ADET") || header.contains(" AY]") || header.matches(".*\\d+ AY.*"))
                        && !header.contains("AYLIK") && !header.contains("TOPLAM")) {
                    pledged = c;
                }
            }
            if (name >= 0) {
                return new Columns(r, name, pledged >= 0 ? pledged : 2, dues >= 0 ? dues : 4, followUp);
            }
        }
        // Başlık bulunamadı: tablodaki varsayılan düzen (B=ad, C=burs adedi, E=aylık aidat, I=kim arasın)
        return new Columns(1, 1, 2, 4, 8);
    }

    /** Sayı ya da formül hücresinin (önbellekteki) sayısal değerini okur; boş hücre 0 sayılır. */
    private BigDecimal readNumber(Row row, int column) {
        if (row == null || column < 0) {
            return BigDecimal.ZERO;
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            return BigDecimal.ZERO;
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }
        if (type == CellType.BLANK) {
            return BigDecimal.ZERO;
        }
        String text = cell.getCellType() == CellType.FORMULA ? cell.getStringCellValue() : excelService.readCell(row, column);
        text = text.replace("TL", "").replace(" ", "").trim();
        if (text.isEmpty() || text.equals("-")) {
            return BigDecimal.ZERO;
        }
        // Türkçe biçim: 7.500,50 → 7500.50
        if (text.contains(",")) {
            text = text.replace(".", "").replace(',', '.');
        } else if (text.matches("\\d{1,3}(\\.\\d{3})+")) {
            text = text.replace(".", "");
        }
        return new BigDecimal(text);
    }

    // ---------------------------------------------------------------- dışa aktarma

    public byte[] exportLedger(Long memberId) {
        MemberSummaryResponse member = accountService.getMember(memberId);
        List<MemberTransactionResponse> rows = accountService.ledger(memberId);

        Workbook workbook = excelService.createWorkbook();
        CellStyle header = excelService.createHeaderStyle(workbook);
        DataFormat format = workbook.createDataFormat();
        CellStyle moneyStyle = workbook.createCellStyle();
        moneyStyle.setDataFormat(format.getFormat("#,##0.00"));
        CellStyle dateStyle = workbook.createCellStyle();
        dateStyle.setDataFormat(format.getFormat("dd.mm.yyyy"));

        Sheet sheet = workbook.createSheet("Cari döküm");
        int r = 0;
        r = info(sheet, header, r, "Bağışçı", member.fullName());
        r = info(sheet, header, r, "Aylık burs adedi", member.pledgedScholarships() + " adet");
        r = infoMoney(sheet, header, moneyStyle, r, "Aylık burs tutarı", member.scholarshipUnit());
        r = infoMoney(sheet, header, moneyStyle, r, "Aylık aidat tutarı", member.monthlyDues());
        r = infoMoney(sheet, header, moneyStyle, r, "Yıllık burs toplamı", member.annualScholarship());
        r = infoMoney(sheet, header, moneyStyle, r, "Yıllık aidat toplamı", member.annualDues());
        r = infoMoney(sheet, header, moneyStyle, r, "Genel toplam", member.grandTotal());
        r = info(sheet, header, r, "Tahakkuk başlangıcı", member.accrualStart());
        r = info(sheet, header, r, "Döküm tarihi", LocalDate.now().toString());
        r++;

        String[] headers = {"Tarih", "Dönem", "İşlem", "Açıklama", "Borç (Tahakkuk)", "Alacak (Tahsilat)", "Bakiye", "Giren"};
        Row headerRow = sheet.createRow(r++);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(header);
        }
        for (MemberTransactionResponse t : rows) {
            Row row = sheet.createRow(r++);
            Cell date = row.createCell(0);
            date.setCellValue(t.transactionDate());
            date.setCellStyle(dateStyle);
            excelService.writeCell(row, 1, t.periodYear() == null ? null
                    : MemberAccountService.formatPeriod(YearMonth.of(t.periodYear(), t.periodMonth())));
            excelService.writeCell(row, 2, t.typeLabel());
            excelService.writeCell(row, 3, t.description());
            money(row, 4, t.debit(), moneyStyle);
            money(row, 5, t.credit(), moneyStyle);
            money(row, 6, t.balance(), moneyStyle);
            excelService.writeCell(row, 7, t.createdBy());
        }
        r++;
        Row total = sheet.createRow(r);
        Cell label = total.createCell(3);
        label.setCellValue("TOPLAM");
        label.setCellStyle(header);
        money(total, 4, member.totalAccrued(), moneyStyle);
        money(total, 5, member.totalCollected(), moneyStyle);
        money(total, 6, member.balance(), moneyStyle);

        int[] widths = {14, 16, 18, 40, 18, 18, 18, 24};
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        return excelService.toBytes(workbook);
    }

    public byte[] exportMembers() {
        List<MemberSummaryResponse> members = accountService.listMembers();
        Workbook workbook = excelService.createWorkbook();
        CellStyle header = excelService.createHeaderStyle(workbook);
        CellStyle moneyStyle = workbook.createCellStyle();
        moneyStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        Sheet sheet = workbook.createSheet("Bağışçı carileri");
        excelService.writeHeaderRow(sheet, header,
                "Ad soyad", "Aylık burs adedi", "Aylık burs tutarı", "Aylık aidat tutarı",
                "Yıllık aidat toplamı", "Yıllık burs toplamı", "Genel toplam", "Kim arasın", "Durum");
        int r = 1;
        for (MemberSummaryResponse m : members) {
            Row row = sheet.createRow(r++);
            excelService.writeCell(row, 0, m.fullName());
            excelService.writeCell(row, 1, m.pledgedScholarships());
            money(row, 2, m.scholarshipUnit(), moneyStyle);
            money(row, 3, m.monthlyDues(), moneyStyle);
            money(row, 4, m.annualDues(), moneyStyle);
            money(row, 5, m.annualScholarship(), moneyStyle);
            money(row, 6, m.grandTotal(), moneyStyle);
            excelService.writeCell(row, 7, m.followUpBy());
            excelService.writeCell(row, 8, m.active() ? "Aktif" : "Pasif");
        }
        return excelService.toBytes(workbook);
    }

    private int info(Sheet sheet, CellStyle header, int r, String label, String value) {
        Row row = sheet.createRow(r);
        Cell cell = row.createCell(0);
        cell.setCellValue(label);
        cell.setCellStyle(header);
        excelService.writeCell(row, 1, value);
        return r + 1;
    }

    private int infoMoney(Sheet sheet, CellStyle header, CellStyle moneyStyle, int r, String label, BigDecimal value) {
        Row row = sheet.createRow(r);
        Cell cell = row.createCell(0);
        cell.setCellValue(label);
        cell.setCellStyle(header);
        money(row, 1, value, moneyStyle);
        return r + 1;
    }

    private static void money(Row row, int column, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value == null) {
            cell.setBlank();
            return;
        }
        cell.setCellValue(value.doubleValue());
        cell.setCellStyle(style);
    }
}
