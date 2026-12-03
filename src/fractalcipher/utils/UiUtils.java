package fractalcipher.utils;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Утилиты для форматирования данных в пользовательском интерфейсе.
 * <p>
 * Содержит методы для приведения размеров файлов и дат к человекочитаемому виду.
 * </p>
 */
public final class UiUtils {

    private UiUtils() {}

    /**
     * Форматирует размер файла для отображения пользователю.
     *
     * @param bytes размер в байтах
     * @return строка вида {@code "12 Б"}, {@code "1.2 КБ"}, {@code "3.4 МБ"}
     */
    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " Б";
        if (bytes < 1024 * 1024) return String.format("%.1f КБ", bytes / 1024.0);
        return String.format("%.1f МБ", bytes / (1024.0 * 1024.0));
    }

    /**
     * Форматирует дату изменения файла для отображения пользователю.
     *
     * @param millis миллисекунды с epoch
     * @return строка в формате {@code dd.MM.yyyy HH:mm}
     */
    public static String formatDate(long millis) {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(millis));
    }
}