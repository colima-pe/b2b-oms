package com.colima.oms;

import org.springframework.boot.SpringApplication;

public class TestB2bOmsApplication {

    public static void main(String[] args) {
        SpringApplication.from(OmsApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
