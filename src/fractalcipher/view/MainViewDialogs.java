package fractalcipher.view;

import fractalcipher.config.AppSettings;
import fractalcipher.utils.AppLogger;
import fractalcipher.utils.HelpTexts;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Path;

/**
 * Содержит статические методы для отображения диалоговых окон главного экрана.
 */
public final class MainViewDialogs {

    private MainViewDialogs() {}

    /**
     * Показывает модальное окно настроек папок по умолчанию и кнопку перехода в режим разработчика.
     *
     * @param owner             главное окно приложения
     * @param onDevModeClicked  колбэк, вызываемый при нажатии кнопки «Режим разработчика»
     */
    public static void showSettingsDialog(Stage owner, Runnable onDevModeClicked) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Настройки");
        dialog.setHeaderText("Папки по умолчанию для сохранения результатов");

        ButtonType saveBtnType = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtnType = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(saveBtnType, cancelBtnType);

        TextField csvField = new TextField(AppSettings.getCsvDir().toAbsolutePath().toString());
        csvField.setEditable(false);
        csvField.setPrefWidth(340);

        Path currentKeys = AppSettings.getKeysDir();
        TextField keysField = new TextField(currentKeys != null ? currentKeys.toAbsolutePath().toString() : "");
        keysField.setPromptText("Рядом с зашифрованным файлом (по умолчанию)");
        keysField.setEditable(false);
        keysField.setPrefWidth(340);

        TextField logsField = new TextField(AppSettings.getLogsDir().toAbsolutePath().toString());
        logsField.setEditable(false);
        logsField.setPrefWidth(340);

        final Path[] chosenCsv = {AppSettings.getCsvDir()};
        final Path[] chosenKeys = {AppSettings.getKeysDir()};
        final Path[] chosenLogs = {AppSettings.getLogsDir()};

        Button browseCsv = new Button("Обзор...");
        browseCsv.setOnAction(e -> {
            File dir = chooseDirectory(owner, "CSV", chosenCsv[0]);
            if (dir != null) { chosenCsv[0] = dir.toPath(); csvField.setText(dir.getAbsolutePath()); }
        });
        Button resetCsv = new Button("Сброс");
        resetCsv.setOnAction(e -> {
            chosenCsv[0] = null;
            csvField.setText(Path.of("benchmarks").toAbsolutePath().toString());
        });

        Button browseKeys = new Button("Обзор...");
        browseKeys.setOnAction(e -> {
            File dir = chooseDirectory(owner, "Keys", chosenKeys[0]);
            if (dir != null) { chosenKeys[0] = dir.toPath(); keysField.setText(dir.getAbsolutePath()); }
        });
        Button resetKeys = new Button("Сброс");
        resetKeys.setOnAction(e -> { chosenKeys[0] = null; keysField.clear(); });

        Button browseLogs = new Button("Обзор...");
        browseLogs.setOnAction(e -> {
            File dir = chooseDirectory(owner, "Logs", chosenLogs[0]);
            if (dir != null) { chosenLogs[0] = dir.toPath(); logsField.setText(dir.getAbsolutePath()); }
        });
        Button resetLogs = new Button("Сброс");
        resetLogs.setOnAction(e -> {
            chosenLogs[0] = null;
            logsField.setText(Path.of("logs").toAbsolutePath().toString());
        });

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(12);
        grid.setPadding(new Insets(14));
        grid.add(new Label("Папка для CSV:"), 0, 0);
        grid.add(csvField, 1, 0); grid.add(browseCsv, 2, 0); grid.add(resetCsv, 3, 0);
        grid.add(new Label("Папка для ключей:"), 0, 1);
        grid.add(keysField, 1, 1); grid.add(browseKeys, 2, 1); grid.add(resetKeys, 3, 1);
        grid.add(new Label("Папка для логов:"), 0, 2);
        grid.add(logsField, 1, 2); grid.add(browseLogs, 2, 2); grid.add(resetLogs, 3, 2);

        Button devModeBtn = new Button("🛠 Режим разработчика (Бенчмарк и все алгоритмы)");
        devModeBtn.setMaxWidth(Double.MAX_VALUE);
        devModeBtn.setStyle("-fx-text-fill: black; -fx-font-weight: bold; -fx-cursor: hand;");
        devModeBtn.setOnAction(e -> {
            dialog.close();
            onDevModeClicked.run();
        });

        VBox contentBox = new VBox(15, grid, new Separator(), devModeBtn);
        contentBox.setPadding(new Insets(10, 0, 0, 0));
        dialog.getDialogPane().setContent(contentBox);

        dialog.showAndWait().ifPresent(bt -> {
            if (bt == saveBtnType) {
                Path oldLogsDir = AppSettings.getLogsDir().toAbsolutePath().normalize();
                AppSettings.setCsvDir(chosenCsv[0]);
                AppSettings.setKeysDir(chosenKeys[0]);
                AppSettings.setLogsDir(chosenLogs[0]);
                Path newLogsDir = AppSettings.getLogsDir().toAbsolutePath().normalize();
                if (!oldLogsDir.equals(newLogsDir)) AppLogger.reconfigure(newLogsDir);
                AppLogger.info("Настройки папок обновлены.");
            }
        });
    }

    /**
     * Показывает модальное окно с краткой справкой по готовым шифрам.
     *
     * @param owner главное окно приложения
     */
    public static void showPresetsInfo(Stage owner) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setTitle("Справка по готовым шифрам");
        alert.setHeaderText("Краткое руководство по выбору шифра");

        TextArea textArea = new TextArea(HelpTexts.getPresetsInfo());
        textArea.setEditable(false);
        textArea.setWrapText(true);
        textArea.setPrefWidth(520);
        textArea.setPrefHeight(350);
        textArea.setStyle("-fx-font-family: 'Segoe UI', sans-serif; -fx-font-size: 13px; -fx-control-inner-background: #f4f4f4; -fx-text-fill: #333;");

        alert.getDialogPane().setContent(textArea);
        alert.showAndWait();
    }

    /**
     * Открывает диалог выбора директории с начальной директорией.
     *
     * @param owner       главное окно
     * @param title       заголовок диалога
     * @param initialPath начальная директория (может быть {@code null})
     * @return выбранная директория или {@code null}, если отменено
     */
    private static File chooseDirectory(Stage owner, String title, Path initialPath) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        if (initialPath != null && initialPath.toFile().isDirectory()) {
            chooser.setInitialDirectory(initialPath.toFile());
        }
        return chooser.showDialog(owner);
    }
}