package ru.zonin.caloriecalc.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;

/**
 * Сервис отправки e-mail уведомлений пользователям через {@link JavaMailSender}.
 *
 * При отключённом SMTP (например, в локальном/тестовом контуре без пароля от почты)
 * безопасно регистрирует текст письма в журнале сервера, не вызывая сбоя запросов.
 */
@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final JavaMailSender mailSender;
    private final boolean mailEnabled;
    private final String fromAddress;

    public EmailNotificationService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        @Value("${app.mail.enabled:false}") boolean mailEnabled,
        @Value("${app.mail.from:noreply@caloriecalc.ru}") String fromAddress
    ) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.mailEnabled = mailEnabled;
        this.fromAddress = fromAddress;
    }

    public DiaryAndTrackingDtos.NotificationStatusDto sendWelcomeEmail(UserEntity user) {
        String subject = "Добро пожаловать в CalorieCalc!";
        String body = String.format(
            "Здравствуйте, %s!\n\nВы успешно зарегистрировались в сервисе расчёта калорийности блюд CalorieCalc.\n"
                + "Ваша текущая суточная норма: %d ккал (Б: %d г, Ж: %d г, У: %d г).\n\nПриятного пользования!",
            user.getFullName(),
            user.getDailyCaloriesTarget(),
            user.getProteinTargetG(),
            user.getFatTargetG(),
            user.getCarbsTargetG()
        );
        return dispatchEmail(user.getEmail(), subject, body);
    }

    public DiaryAndTrackingDtos.NotificationStatusDto sendDailyDigestEmail(
        UserEntity user,
        DiaryAndTrackingDtos.DailySummaryDto summary
    ) {
        String subject = "CalorieCalc: сводка питания за " + summary.dateIso();
        String body = String.format(
            "Здравствуйте, %s!\n\nВаша сводка за %s:\n"
                + "• Калории: %.1f / %d ккал\n"
                + "• Белки: %.1f / %d г\n"
                + "• Жиры: %.1f / %d г\n"
                + "• Углеводы: %.1f / %d г\n"
                + "• Вода: %d / %d мл\n\nЗаписей в дневнике: %d.",
            user.getFullName(),
            summary.dateIso(),
            summary.totalCalories(), user.getDailyCaloriesTarget(),
            summary.totalProtein(), user.getProteinTargetG(),
            summary.totalFat(), user.getFatTargetG(),
            summary.totalCarbs(), user.getCarbsTargetG(),
            summary.totalWaterMl(), user.getWaterTargetMl(),
            summary.entriesCount()
        );
        return dispatchEmail(user.getEmail(), subject, body);
    }

    private DiaryAndTrackingDtos.NotificationStatusDto dispatchEmail(String to, String subject, String body) {
        if (mailEnabled && mailSender != null) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromAddress);
                msg.setTo(to);
                msg.setSubject(subject);
                msg.setText(body);
                mailSender.send(msg);
                return new DiaryAndTrackingDtos.NotificationStatusDto(
                    to, subject, "SMTP_SENT", "Письмо успешно отправлено на " + to
                );
            } catch (Exception ex) {
                log.warn("Не удалось отправить SMTP-письмо на {}: {}", to, ex.getMessage());
                return new DiaryAndTrackingDtos.NotificationStatusDto(
                    to, subject, "LOGGED_FALLBACK", "SMTP недоступен (" + ex.getMessage() + "), письмо сохранено в лог"
                );
            }
        }
        log.info("[EMAIL PREVIEW] To: {} | Subject: {}\n{}", to, subject, body);
        return new DiaryAndTrackingDtos.NotificationStatusDto(
            to, subject, "LOGGED_ONLY", "Режим логирования активен (SMTP отключён в конфигурации)"
        );
    }
}
