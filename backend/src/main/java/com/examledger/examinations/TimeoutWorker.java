package com.examledger.examinations;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TimeoutWorker {
  private final ExaminationService service;

  public TimeoutWorker(ExaminationService service) {
    this.service = service;
  }

  @Scheduled(fixedDelay = 5000)
  public void submitExpiredAttempts() {
    service.expireDue();
  }
}
