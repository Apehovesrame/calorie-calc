package ru.zonin.caloriecalc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Точка входа серверного приложения «Сервис расчёта калорийности блюд».
 */
@SpringBootApplication
public class CalorieCalcServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CalorieCalcServerApplication.class, args);
    }
}
