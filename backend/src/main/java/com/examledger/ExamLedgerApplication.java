package com.examledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ExamLedgerApplication {
    public static void main(String[] args) {
        SpringApplication.run(ExamLedgerApplication.class, args);
    }
}
