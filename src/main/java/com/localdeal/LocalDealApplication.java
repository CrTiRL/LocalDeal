package com.localdeal;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.localdeal.mapper")
public class LocalDealApplication {
  public static void main(String[] args) {
    SpringApplication.run(LocalDealApplication.class, args);
  }
}
