package fractalcipher.utils;

import fractalcipher.config.CipherMode;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.File;
import java.util.*;

/**
 * Разрешает конфликты имён файлов при сохранении (диалог в стиле проводника Windows).
 * <p>
 * Класс инкапсулирует логику сравнения имён исходных и целевых файлов,
 * а также отображение модального окна для выбора действия пользователем
 * (заменить, пропустить или применить решение ко всем оставшимся конфликтам).
 * </p>
 */
public class FileConflictResolver {

    /**
     * Результат одного диалога разрешения конфликта.
     *
     * @param replace    {@code true}, если пользователь выбрал «Заменить»; {@code false} для «Пропустить».
     * @param applyToAll {@code true}, если нужно применить это же действие ко всем оставшимся конфликтам.
     */
    public record ConflictChoice(boolean replace, boolean applyToAll) {}

    /**
     * Обнаруживает конфликты имён в целевой папке и спрашивает пользователя, как их разрешить.
     *
     * @param selectedFile исходный файл или папка (может быть {@code null}, если режим не требует входа)
     * @param outputDir    папка сохранения результата
     * @param mode         режим работы (влияет на правило формирования целевого имени)
     * @param ownerStage   главное окно приложения для привязки модального диалога
     * @return {@code null}, если пользователь нажал «Отмена» (операция должна быть прервана);
     *         {@code Set} из исходных файлов, которые пользователь решил пропустить (пустой набор — заменять всё).
     */
    public static Set<File> resolve(File selectedFile, File outputDir, CipherMode mode, Stage ownerStage) {
        if (outputDir == null || selectedFile == null) {
            return new HashSet<>();
        }

        List<File> sources = new ArrayList<>();
        if (mode == CipherMode.BENCRYPT || mode == CipherMode.BENDECRYPT) {
            File[] arr = selectedFile.listFiles(f -> f.isFile() && (
                    mode == CipherMode.BENCRYPT
                            ? CipherUtils.isImageToEncrypt(f.getName())
                            : f.getName().endsWith(CipherUtils.ENCRYPTED_SUFFIX + ".png")));
            if (arr != null) Collections.addAll(sources, arr);
        } else {
            sources.add(selectedFile);
        }

        List<File> conflictSources = new ArrayList<>();
        Map<File, File> srcToTarget = new HashMap<>();
        for (File src : sources) {
            String targetName = computeTargetName(mode, src);
            File target = new File(outputDir, targetName);
            if (target.exists()) {
                conflictSources.add(src);
                srcToTarget.put(src, target);
            }
        }

        Set<File> toSkip = new HashSet<>();
        if (conflictSources.isEmpty()) {
            return toSkip;
        }

        Boolean applyToAllReplace = null;
        for (int i = 0; i < conflictSources.size(); i++) {
            File src = conflictSources.get(i);
            File target = srcToTarget.get(src);
            if (applyToAllReplace != null) {
                if (!applyToAllReplace) toSkip.add(src);
                continue;
            }
            ConflictChoice choice = showReplaceDialog(src, target, i + 1, conflictSources.size(), ownerStage);
            if (choice == null) return null; // Отмена
            if (!choice.replace()) toSkip.add(src);
            if (choice.applyToAll()) applyToAllReplace = choice.replace();
        }
        return toSkip;
    }

    /**
     * Формирует имя целевого файла на основе режима работы.
     *
     * @param mode режим (шифрование/расшифровка)
     * @param src  исходный файл
     * @return имя целевого файла без пути
     */
    private static String computeTargetName(CipherMode mode, File src) {
        boolean decryptMode = (mode == CipherMode.DECRYPT || mode == CipherMode.BENDECRYPT);
        return decryptMode
                ? CipherUtils.baseName(src.getName()).replace(CipherUtils.ENCRYPTED_SUFFIX, "") + "_decrypted.png"
                : CipherUtils.safeStem(src.getName()) + CipherUtils.ENCRYPTED_SUFFIX + ".png";
    }

    /**
     * Отображает диалоговое окно «Файл уже существует».
     *
     * @param source      исходный файл
     * @param target      существующий целевой файл
     * @param index       порядковый номер конфликта (от 1)
     * @param total       общее количество конфликтов
     * @param ownerStage  главное окно приложения
     * @return выбор пользователя или {@code null}, если нажата «Отмена»
     */
    private static ConflictChoice showReplaceDialog(File source, File target, int index, int total, Stage ownerStage) {
        Dialog<ConflictChoice> dialog = new Dialog<>();
        dialog.initOwner(ownerStage);
        dialog.setTitle("Файл уже существует");
        dialog.setHeaderText(null);

        Label icon = new Label("⚠");
        icon.setStyle("-fx-font-size: 36px; -fx-text-fill: #f0a500; -fx-padding: 0 10 0 0;");
        dialog.getDialogPane().setGraphic(icon);

        ButtonType btnReplace = new ButtonType("Заменить", ButtonBar.ButtonData.YES);
        ButtonType btnSkip = new ButtonType("Пропустить", ButtonBar.ButtonData.NO);
        ButtonType btnCancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(btnReplace, btnSkip, btnCancel);

        Label header = new Label("В этой папке уже есть файл \"" + target.getName() + "\".");
        header.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label existInfo = new Label("  " + UiUtils.formatSize(target.length()) + "   "
                + UiUtils.formatDate(target.lastModified()) + "\n  " + target.getAbsolutePath());
        existInfo.setStyle("-fx-font-size: 12px; -fx-text-fill: #555;");

        Label newInfo = new Label("  " + UiUtils.formatSize(source.length()) + "   "
                + UiUtils.formatDate(source.lastModified()) + "\n  " + source.getAbsolutePath());
        newInfo.setStyle("-fx-font-size: 12px; -fx-text-fill: #555;");

        CheckBox applyToAll = new CheckBox();
        if (total <= 1) {
            applyToAll.setVisible(false);
            applyToAll.setManaged(false);
        } else {
            applyToAll.setText("Применить ко всем оставшимся (" + (total - index) + " из " + total + ")");
        }

        VBox content = new VBox(8, header, new Separator(), new Label("Существующий файл:"), existInfo,
                new Separator(), new Label("Исходный файл:"), newInfo, new Separator(), applyToAll);
        content.setPadding(new Insets(10));
        content.setPrefWidth(560);
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(bt -> {
            if (bt == null || bt == btnCancel) return null;
            return new ConflictChoice(bt == btnReplace, applyToAll.isSelected());
        });
        return dialog.showAndWait().orElse(null);
    }
}