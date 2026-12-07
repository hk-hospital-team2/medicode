package com.medicode;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 병원 약품 품목 마스터 정합성 점검 시스템 (MediCode). */
@SpringBootApplication
@EnableScheduling
public class MediCodeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MediCodeApplication.class, args);
    }
}
