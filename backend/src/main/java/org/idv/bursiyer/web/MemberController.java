package org.idv.bursiyer.web;

import org.idv.bursiyer.service.MemberAccountService;
import org.idv.bursiyer.service.MemberExcelService;
import org.idv.bursiyer.web.dto.AccrualResult;
import org.idv.bursiyer.web.dto.CollectionRequest;
import org.idv.bursiyer.web.dto.MemberImportResult;
import org.idv.bursiyer.web.dto.MemberRequest;
import org.idv.bursiyer.web.dto.MemberSummaryResponse;
import org.idv.bursiyer.web.dto.MemberTransactionResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

/** Bağışçı carileri: aylık burs + aidat tahakkuku, tahsilat, Excel döküm. */
@RestController
@RequestMapping("/api/v1/members")
public class MemberController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final MemberAccountService accountService;
    private final MemberExcelService excelService;

    public MemberController(MemberAccountService accountService, MemberExcelService excelService) {
        this.accountService = accountService;
        this.excelService = excelService;
    }

    @GetMapping
    public List<MemberSummaryResponse> list() {
        return accountService.listMembers();
    }

    @GetMapping("/{id}")
    public MemberSummaryResponse get(@PathVariable Long id) {
        return accountService.getMember(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberSummaryResponse create(@RequestBody MemberRequest request) {
        return accountService.createMember(request);
    }

    @PutMapping("/{id}")
    public MemberSummaryResponse update(@PathVariable Long id, @RequestBody MemberRequest request) {
        return accountService.updateMember(id, request);
    }

    @GetMapping("/{id}/transactions")
    public List<MemberTransactionResponse> transactions(@PathVariable Long id) {
        return accountService.ledger(id);
    }

    @PostMapping("/{id}/collections")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberSummaryResponse addCollection(@PathVariable Long id, @RequestBody CollectionRequest request) {
        return accountService.addCollection(id, request);
    }

    @DeleteMapping("/transactions/{transactionId}")
    public MemberSummaryResponse deleteCollection(@PathVariable Long transactionId) {
        return accountService.deleteCollection(transactionId);
    }

    /** Eksik tahakkukları şimdi oluşturur (gece işini beklemeden). */
    @PostMapping("/accrue")
    public AccrualResult accrue() {
        return accountService.accrueCurrentMonth();
    }

    /** accrualStart: yeni eklenen bağışçılar için tahakkuk başlangıç ayı (yyyy-MM). */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MemberImportResult importMembers(
            @RequestParam("file") MultipartFile file,
            @RequestParam("accrualStart") String accrualStart
    ) {
        return excelService.importMembers(file, MemberAccountService.parsePeriod(accrualStart), true);
    }

    @GetMapping("/{id}/export/excel")
    public ResponseEntity<byte[]> exportLedger(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cari-dokum-" + id + ".xlsx\"")
                .contentType(XLSX)
                .body(excelService.exportLedger(id));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportMembers() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bagisci-carileri.xlsx\"")
                .contentType(XLSX)
                .body(excelService.exportMembers());
    }
}
