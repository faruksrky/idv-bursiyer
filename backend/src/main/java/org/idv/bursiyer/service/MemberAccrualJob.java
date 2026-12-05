package org.idv.bursiyer.service;

import org.idv.bursiyer.web.dto.AccrualResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Bağışçı carilerine aylık burs ve aidat tahakkukunu otomatik yapar.
 * Her gece çalışır; tahakkuk idempotent olduğu için yalnızca eksik aylar eklenir
 * (ayın 1'inde yeni ay tahakkuk eder, sunucu kapalı kaldıysa açılınca kapanır).
 */
@Component
public class MemberAccrualJob {

    private static final Logger LOG = LoggerFactory.getLogger(MemberAccrualJob.class);

    private final MemberAccountService accountService;

    public MemberAccrualJob(MemberAccountService accountService) {
        this.accountService = accountService;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Europe/Istanbul")
    public void nightly() {
        run();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        run();
    }

    private void run() {
        try {
            AccrualResult result = accountService.accrueCurrentMonth();
            if (result.createdCount() > 0) {
                LOG.info("Bağışçı carileri: {} tahakkuk kaydı oluşturuldu ({} dahil)",
                        result.createdCount(), result.throughPeriod());
            }
        } catch (RuntimeException exception) {
            LOG.error("Bağışçı tahakkuku çalıştırılamadı", exception);
        }
    }
}
