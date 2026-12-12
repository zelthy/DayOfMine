package com.dayofmine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class DayOfMineApplication {
  public static void main(String[] args) { SpringApplication.run(DayOfMineApplication.class, args); }
}
