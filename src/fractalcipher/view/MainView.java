package fractalcipher.view;

import fractalcipher.config.CipherMode;
import fractalcipher.config.DiffusionMode;
import fractalcipher.config.PermutationMode;
import fractalcipher.utils.*;
import fractalcipher.controller.CipherController;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.*;
import java.util.function.Consumer;

/**
 * Главный экран приложения (JavaFX): выбор режима, методов и файлов,
 * предпросмотр с переключением «Оригинал / Результат», настройки папок
 * по умолчанию и кнопка «Запустить».
 * <p>
 * Вспомогательная логика (справки, диалоги, проверка конфликтов) вынесена в
 * {@link HelpTexts}, {@link MainViewDialogs} и {@link FileConflictResolver}.
 * </p>
 *
 * @author FractalCipher Team
 * @see fractalcipher.run.Main
 * @see fractalcipher.controller.CipherController
 */
public class MainView {

    /** Ссылка на контроллер для вызова бизнес-логики (поиск в сети). */
    private final CipherController controller;

    /** Корневой контейнер экрана.*/
    private final BorderPane root = new BorderPane();

    /** Основной экран (с превью и пресетами). */
    private Node mainScreenNode;
    /** Экран расширенных настроек (полный список алгоритмов). */
    private Node advancedScreenNode;

    /** Область предпросмотра выбранного или результирующего изображения. */
    private final ImageView preview = new ImageView();

    /** Кэш исходного изображения (для переключения режима предпросмотра). */
    private Image originalPreviewImage;
    /** Кэш результирующего изображения после шифрования/расшифровки. */
    private Image resultPreviewImage;
    /** Флаг: сейчас в области предпросмотра отображается результат ({@code true}) или оригинал ({@code false}). */
    private boolean showingResult = false;
    /** Кнопка-переключатель режима предпросмотра («Оригинал / Результат»). */
    private ToggleButton previewSwitchButton;
    /** Подпись текущего режима в верхней панели предпросмотра. */
    private Label previewTitleLabel;

    // текущее состояние выбора
    /** Выбранный входной файл или папка. */
    private File selectedFile;
    /** Выбранная папка результата. */
    private File outputDir;
    /** Флаг: режим выбран (блокирует зону входа до этого момента). */
    private boolean modeChosen = false;
    /** Флаг: входной файл/папка выбраны. */
    private boolean inputChosen = false;
    /** Флаг: папка результата выбрана. */
    private boolean outputChosen = false;

    /** Группа кнопок режима. */
    private final ToggleGroup modeGroup = new ToggleGroup();
    /** Группа кнопок источника перестановки. */
    private final ToggleGroup permGroup = new ToggleGroup();
    /** Группа кнопок источника диффузии. */
    private final ToggleGroup diffGroup = new ToggleGroup();
    /** Группа кнопок пресетов (готовых шифров). */
    private final ToggleGroup presetGroup = new ToggleGroup();

    /** Кнопка бенчмарка (скрыта в обычном режиме). */
    private ToggleButton benchmarkBtn;
    /** Кнопка расширенных настроек (скрыта в обычном режиме). */
    private Button advancedBtn;
    /** Кнопка возврата из режима разработчика. */
    private Button backBtn;
    /** Заголовок «Режим разработчика». */
    private Label devLabel;

    /** Текущий выбранный алгоритм перестановки. */
    private PermutationMode currentPerm = null;
    /** Текущий выбранный алгоритм диффузии. */
    private DiffusionMode currentDiff = null;
    /** Флаг: выбран кастомный шифр (через расширенные настройки), а не пресет. */
    private boolean isCustomCipherSelected = false;
    /** Метка, показывающая выбранный кастомный шифр. */
    private Label customCipherLabel;

    /** Метка под зоной входа: показывает выбранный файл/папку. */
    private final Label fileLabel = new Label("Файл не выбран");
    /** Метка под зоной выхода: показывает выбранную папку результата. */
    private final Label outputLabel = new Label("Папка результата не выбрана");
    /** Поддерживаемые расширения изображений (для FileChooser и подсказок). */
    private final List<String> image_extensions = fractalcipher.domain.Image.getImageExtensions();

    // ссылки на элементы, чтобы управлять их доступностью
    /** Сетка кнопок перестановки — для управления доступностью. */
    private GridPane permutationGrid;
    /** Сетка кнопок диффузии — для управления доступностью. */
    private GridPane diffusionGrid;
    /** Кнопка «Запустить». */
    private Button runButton;
    /** Подсказка в зоне входа. */
    private Label dropHint;
    /** Кнопка выбора входного файла/папки. */
    private Button chooseButton;
    /** Контейнер зоны входа (для drag&drop и disable). */
    private VBox dropZoneBox;

    /** Подсказка в зоне выхода. */
    private Label outputHint;
    /** Кнопка выбора папки результата. */
    private Button chooseOutputButton;
    /** Контейнер зоны выхода. */
    private VBox outputZoneBox;

    /** Контейнер для сетевых настроек (IP и кнопка поиска). */
    private VBox networkBox;
    /** Метка с локальным IP-адресом (для режима «Получить»). */
    private Label serverIpLabel;
    /** Контейнер для поля ввода IP получателя (для режима «Отправить»). */
    private HBox clientIpBox;
    /** Поле для ввода или выбора IP-адреса получателя. */
    private ComboBox<String> ipAddressField;

    /**
     * "ЧИСТЫЙ" СЛОВАРЬ ДЛЯ ПЕРЕДАЧИ В Main:
     * CipherMode.class     → выбранный режим
     * PermutationMode.class→ выбранный источник перестановки
     * DiffusionMode.class  → выбранный источник диффузии
     * File.class           → входной файл или папка
     * Path.class           → папка, куда класть результат
     */
    private static Map<Class<?>, Object> userParams = null;

    /**
     * @return последний опубликованный выбор (может быть {@code null},
     * если пользователь ещё ни разу не нажимал «Запустить»)
     */
    public static Map<Class<?>, Object> getUserParams() {
        return userParams;
    }

    /** Обработчики выбора (для отладки UI). */
    private final Map<Enum<?>, Consumer<Enum<?>>> handlers = new HashMap<>();

    /**
     * Внутренний класс для готового шифра (пресета).
     *
     * @param displayName отображаемое имя
     * @param perm        выбранный фрактал
     * @param diff        выбранная хаотическая карта
     */
    private record CipherPreset(String displayName, PermutationMode perm, DiffusionMode diff) {
    }

    /** Топ-5 комбинаций по результатам исследования. */
    private final List<CipherPreset> topPresets = List.of(
            new CipherPreset("1. Burning ship + Logistic", PermutationMode.BURNING_SHIP, DiffusionMode.LOGISTIC),
            new CipherPreset("2. Mandelbrot + Logistic", PermutationMode.MANDELBROT, DiffusionMode.LOGISTIC),
            new CipherPreset("3. Burning ship + Arnold", PermutationMode.BURNING_SHIP, DiffusionMode.ARNOLD),
            new CipherPreset("4. Julia + Logistic", PermutationMode.JULIA, DiffusionMode.LOGISTIC),
            new CipherPreset("5. Julia + Arnold", PermutationMode.JULIA, DiffusionMode.ARNOLD)
    );

    /**
     * @return корневой узел для помещения в {@link javafx.scene.Scene}
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Создаёт экран: регистрирует обработчики, строит левую колонку
     * и область предпросмотра с верхней панелью настроек и переключения.
     *
     * @param controller контроллер для вызова бизнес-логики
     */
    public MainView(CipherController controller) {
        this.controller = controller;
        registerHandlers();

        // Создаем экраны
        this.mainScreenNode = buildMainScreen();
        this.advancedScreenNode = buildAdvancedScreen();
        this.advancedScreenNode.setVisible(false); // Расширенный экран изначально скрыт

        // Складываем их в StackPane, чтобы они накладывались друг на друга
        StackPane screenStack = new StackPane(mainScreenNode, advancedScreenNode);
        root.setCenter(screenStack);

        updateEnabledState();
    }

    /**
     * Вызывается из JavaFX Application Thread после завершения одиночного
     * шифрования или расшифровки.
     * <p>
     * Загружает результирующее изображение в кэш предпросмотра, активирует
     * кнопку-переключатель «Оригинал / Результат» и автоматически переключает
     * область просмотра на готовый результат в основном окне.
     * </p>
     *
     * @param resultFile файл сохранённого результирующего изображения
     */
    public void onOperationCompleted(File resultFile) {
        if (resultFile == null || !resultFile.exists()) return;
        try {
            this.resultPreviewImage = new Image(resultFile.toURI().toString());
            this.showingResult = true;
            if (previewSwitchButton != null) {
                previewSwitchButton.setSelected(true);
            }
            updatePreviewDisplay();
        } catch (Exception ex) {
            AppLogger.error("Не удалось загрузить результирующее изображение для предпросмотра", ex);
        }
    }

    /**
     * Выводит сообщение в консоль (в текущей реализации UI не имеет статус-бара).
     *
     * @param message текст сообщения
     */
    public void onMessage(String message) {
        if (message == null) return;
        System.out.println("[UI Message] " + message);
    }

    // ==========================================================
    //  ПЕРЕВОДЫ И РЕГИСТРАЦИЯ
    // ==========================================================

    /**
     * @param mode режим работы
     * @return русскоязычное название режима для интерфейса
     */
    private static String translate(CipherMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case ENCRYPT -> "Шифрование"; case DECRYPT -> "Расшифровка";
            case BENCHMARK -> "Бенчмарк"; case BENCRYPT -> "Шифрование папки";
            case BENDECRYPT -> "Расшифровка папки"; case NETWORK_SEND -> "Отправить по сети";
            case NETWORK_RECEIVE -> "Получить по сети";
        };
    }

    /**
     * @param mode источник перестановки
     * @return русскоязычное название фрактала для интерфейса
     */
    private static String translate(PermutationMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case MANDELBROT -> "Мандельброт"; case JULIA -> "Жюлиа";
            case CANTOR -> "Кантор"; case BURNING_SHIP -> "Горящий корабль";
            case SIERPINSKI -> "Серпинский"; case DRAGON -> "Дракон";
        };
    }

    /**
     * @param mode источник диффузии
     * @return русскоязычное название хаотической карты для интерфейса
     */
    private static String translate(DiffusionMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case LOGISTIC -> "Логистическая"; case HENON -> "Хенон";
            case TENT -> "Тент"; case LORENZ -> "Лоренц";
            case ROSSLER -> "Рёсслер"; case ARNOLD -> "Арнольд";
        };
    }

    /**
     * Универсальный метод перевода для любого enum-значения (для логирования).
     * Если тип неизвестен — возвращает {@link Enum#name()}.
     *
     * @param value значение enum
     * @return строка для отображения
     */
    private static String translateAny(Enum<?> value) {
        if (value instanceof CipherMode m) return translate(m);
        if (value instanceof PermutationMode m) return translate(m);
        if (value instanceof DiffusionMode m) return translate(m);
        return String.valueOf(value);
    }

    /**
     * Регистрирует обработчики выбора. Сейчас каждый обработчик
     * просто пишет выбранное значение в консоль — полезно для отладки UI.
     */
    private void registerHandlers() {
        for (CipherMode m : CipherMode.values()) handlers.put(m, key -> System.out.println("Режим: " + translate(m)));
        for (PermutationMode m : PermutationMode.values()) handlers.put(m, key -> System.out.println("Перестановка: " + translate(m)));
        for (DiffusionMode m : DiffusionMode.values()) handlers.put(m, key -> System.out.println("Диффузия: " + translate(m)));
    }

    // ==========================================================
    //  СЛУШАТЕЛИ И ГЕТТЕРЫ
    // ==========================================================

    /**
     * Реакция на выбор любой кнопки (режим / перестановка / диффузия).
     * Если выбрано новое значение {@link CipherMode}, сбрасывает
     * входной файл, выходную папку и предпросмотр.
     *
     * @param btn нажатая кнопка (её {@code getUserData()} — значение enum)
     */
    private void onOptionSelected(ToggleButton btn) {
        Object key = btn.getUserData();
        if (!(key instanceof Enum<?> enumKey)) return;

        Consumer<Enum<?>> handler = handlers.get(enumKey);
        if (handler != null) handler.accept(enumKey);

        if (enumKey instanceof CipherMode) {
            modeChosen = true;
            inputChosen = false;
            outputChosen = false;
            selectedFile = null;
            outputDir = null;
            fileLabel.setText(isFolderMode() ? "Папка не выбрана" : "Файл не выбран");
            outputLabel.setText("Папка результата не выбрана");
            clearPreviewImages();

            CipherMode mode = getSelectedMode();
            boolean isSender = (mode == CipherMode.NETWORK_SEND);
            boolean isReceiver = (mode == CipherMode.NETWORK_RECEIVE);

            if (networkBox != null) {
                networkBox.setVisible(isSender || isReceiver);
                networkBox.setManaged(isSender || isReceiver);
                serverIpLabel.setVisible(isReceiver);
                serverIpLabel.setManaged(isReceiver);
                clientIpBox.setVisible(isSender);
                clientIpBox.setManaged(isSender);
            }
        }
        updateEnabledState();
    }

    /**
     * @return выбранный режим или {@code null}, если ничего не выбрано
     */
    private CipherMode getSelectedMode() {
        return (modeGroup.getSelectedToggle() instanceof ToggleButton btn) ? (CipherMode) btn.getUserData() : null;
    }

    /**
     * @return {@code true}, если выбран режим пакетной обработки папки
     */
    private boolean isFolderMode() {
        CipherMode m = getSelectedMode();
        return m == CipherMode.BENCRYPT || m == CipherMode.BENDECRYPT;
    }

    /**
     * Переключает интерфейс на экран расширенных настроек.
     */
    private void switchToAdvancedScreen() {
        advancedScreenNode.setVisible(true);
        mainScreenNode.setVisible(false);
    }

    /**
     * Возвращает интерфейс на главный экран.
     */
    private void switchToMainScreen() {
        mainScreenNode.setVisible(true);
        advancedScreenNode.setVisible(false);
    }

    /**
     * Переключает интерфейс в режим разработчика.
     * Показывает кнопку бенчмарка, расширенные настройки и кнопку "Назад".
     */
    private void switchToAdvancedMode() {
        backBtn.setVisible(true); backBtn.setManaged(true);
        devLabel.setVisible(true); devLabel.setManaged(true);
        benchmarkBtn.setVisible(true); benchmarkBtn.setManaged(true);
        advancedBtn.setVisible(true); advancedBtn.setManaged(true);
        updateEnabledState();
    }

    /**
     * Возвращает интерфейс в обычный режим.
     * Скрывает бенчмарк, расширенные настройки и кнопку "Назад".
     * Если был выбран Бенчмарк, сбрасывает режим.
     */
    private void switchToNormalMode() {
        if (getSelectedMode() == CipherMode.BENCHMARK) {
            modeGroup.selectToggle(null);
            modeChosen = false; inputChosen = false; outputChosen = false;
            selectedFile = null; outputDir = null;
            fileLabel.setText("Файл не выбран");
            outputLabel.setText("Папка результата не выбрана");
            clearPreviewImages();
        }
        backBtn.setVisible(false); backBtn.setManaged(false);
        devLabel.setVisible(false); devLabel.setManaged(false);
        benchmarkBtn.setVisible(false); benchmarkBtn.setManaged(false);
        advancedBtn.setVisible(false); advancedBtn.setManaged(false);
        updateEnabledState();
    }

    // ==========================================================
    //  ПОСТРОЕНИЕ ИНТЕРФЕЙСА
    // ==========================================================

    /**
     * Собирает основной экран приложения из левой панели и области предпросмотра.
     *
     * @return узел основного экрана
     */
    private Node buildMainScreen() {
        BorderPane mainPane = new BorderPane();
        mainPane.setLeft(buildSidebar());
        mainPane.setCenter(buildPreviewArea());
        return mainPane;
    }

    /**
     * Строит левую панель: зона входа, режимы, методы, зона выхода, кнопка «Запустить».
     *
     * @return узел левой панели (в ScrollPane)
     */
    private Node buildSidebar() {
        VBox sidebar = new VBox(12);
        sidebar.setPadding(new Insets(12));
        sidebar.setPrefWidth(320);
        sidebar.setStyle("-fx-background-color: #2b2b2b;");

        backBtn = new Button("← Вернуться в обычный режим");
        backBtn.setMaxWidth(Double.MAX_VALUE);
        backBtn.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        backBtn.setOnAction(e -> switchToNormalMode());
        backBtn.setVisible(false); backBtn.setManaged(false);

        devLabel = new Label("РЕЖИМ РАЗРАБОТЧИКА");
        devLabel.setStyle("-fx-text-fill: #f0a500; -fx-font-weight: bold; -fx-font-size: 14px;");
        devLabel.setMaxWidth(Double.MAX_VALUE);
        devLabel.setAlignment(Pos.CENTER);
        devLabel.setVisible(false); devLabel.setManaged(false);

        sidebar.getChildren().addAll(
                backBtn, devLabel,
                buildDropZone(), fileLabel,
                new Separator(),
                section("Режим", buildModeButtons()),
                section("Обмен по сети", buildNetworkButtons()),
                buildPresetSection(),
                new Separator(),
                buildOutputZone(), outputLabel,
                new Separator(),
                buildRunButton()
        );

        ScrollPane scroll = new ScrollPane(sidebar);
        scroll.setFitToWidth(true);
        scroll.setPrefWidth(340);
        scroll.setStyle("-fx-background: #2b2b2b;");
        return scroll;
    }

    /**
     * Создает полноценный экран расширенных настроек.
     *
     * @return узел экрана расширенных настроек
     */
    private Node buildAdvancedScreen() {
        BorderPane pane = new BorderPane();
        pane.setStyle("-fx-background-color: #1e1e1e;");

        HBox topBar = new HBox(15);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(15));
        topBar.setStyle("-fx-background-color: #252526; -fx-border-color: #3a3a3a; -fx-border-width: 0 0 1 0;");

        Button applyAndBackBtn = new Button("← Применить и вернуться");
        applyAndBackBtn.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        applyAndBackBtn.setOnAction(e -> {
            if (permGroup.getSelectedToggle() != null && diffGroup.getSelectedToggle() != null) {
                currentPerm = (PermutationMode) ((ToggleButton) permGroup.getSelectedToggle()).getUserData();
                currentDiff = (DiffusionMode) ((ToggleButton) diffGroup.getSelectedToggle()).getUserData();
                presetGroup.selectToggle(null);
                isCustomCipherSelected = true;
                if (customCipherLabel != null) {
                    customCipherLabel.setText("Свой шифр: " + translate(currentPerm) + " + " + translate(currentDiff));
                    customCipherLabel.setVisible(true); customCipherLabel.setManaged(true);
                }
                updateEnabledState();
                switchToMainScreen();
            } else {
                showAlert("Пожалуйста, выберите и перестановку, и диффузию.");
            }
        });

        Button cancelBtn = new Button("Отмена");
        cancelBtn.setStyle("-fx-background-color: #444; -fx-text-fill: white; -fx-cursor: hand;");
        cancelBtn.setOnAction(e -> switchToMainScreen());

        Label title = new Label("Расширенные настройки шифра");
        title.setStyle("-fx-text-fill: white; -fx-font-size: 16px; -fx-font-weight: bold;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        topBar.getChildren().addAll(title, spacer, cancelBtn, applyAndBackBtn);
        pane.setTop(topBar);

        buildPermutationButtons(); buildDiffusionButtons();
        if (currentPerm != null && currentDiff != null) {
            selectToggleByValue(permutationGrid, permGroup, currentPerm);
            selectToggleByValue(diffusionGrid, diffGroup, currentDiff);
        }

        VBox content = new VBox(20);
        content.setPadding(new Insets(30));
        content.setAlignment(Pos.TOP_LEFT);

        Label permLabel = new Label("Источник перестановки:"); permLabel.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");
        Label diffLabel = new Label("Источник диффузии:"); diffLabel.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");
        Label infoLabel = new Label("Справка по выбранному алгоритму:"); infoLabel.setStyle("-fx-text-fill: #f0a500; -fx-font-weight: bold; -fx-padding: 10 0 0 0;");

        TextArea infoArea = new TextArea();
        infoArea.setEditable(false);
        infoArea.setWrapText(true);
        infoArea.setPrefHeight(130);
        infoArea.setStyle("-fx-control-inner-background: #252526; -fx-text-fill: #e0e0e0; -fx-font-family: 'Segoe UI', sans-serif; -fx-font-size: 13px;");
        infoArea.setText("Выберите фрактал и хаотическую карту, чтобы увидеть подробную справку об их скорости и надежности.");

        permGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT != null && newT.getUserData() instanceof PermutationMode p) infoArea.setText(HelpTexts.getPermutationHelp(p));
        });
        diffGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT != null && newT.getUserData() instanceof DiffusionMode d) infoArea.setText(HelpTexts.getDiffusionHelp(d));
        });

        content.getChildren().addAll(permLabel, permutationGrid, diffLabel, diffusionGrid, infoLabel, infoArea);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #1e1e1e;");
        pane.setCenter(scroll);
        return pane;
    }

    /**
     * Строит секцию «Готовый шифр» с кнопкой вызова справки.
     *
     * @return узел секции
     */
    private Node buildPresetSection() {
        Label lbl = new Label("Готовый шифр");
        lbl.setStyle("-fx-text-fill: white; -fx-font-weight: bold;");

        Button infoBtn = new Button("i");
        infoBtn.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold; -fx-min-width: 16px; -fx-min-height: 16px; -fx-padding: 0; -fx-background-radius: 8; -fx-cursor: hand;");
        infoBtn.setTooltip(new Tooltip("Справка: какой шифр для чего лучше подходит"));
        infoBtn.setOnAction(e -> MainViewDialogs.showPresetsInfo(getStage()));

        HBox header = new HBox(6, lbl, infoBtn);
        header.setAlignment(Pos.CENTER_LEFT);
        return new VBox(6, header, buildPresetButtons());
    }

    /**
     * Строит группу кнопок для выбора локальных режимов работы.
     *
     * @return узел сетки режимов
     */
    private Node buildModeButtons() {
        GridPane grid = new GridPane();
        grid.setHgap(6); grid.setVgap(6);

        addToggle(grid, "Шифрование",     CipherMode.ENCRYPT,    modeGroup, 0, 0);
        addToggle(grid, "Расшифровка",    CipherMode.DECRYPT,    modeGroup, 1, 0);
        addToggle(grid, "Шифр. папки",    CipherMode.BENCRYPT,   modeGroup, 0, 1);
        addToggle(grid, "Расшиф. папки",  CipherMode.BENDECRYPT, modeGroup, 1, 1);

        benchmarkBtn = addToggle(grid, "Бенчмарк", CipherMode.BENCHMARK, modeGroup, 0, 2);
        benchmarkBtn.setVisible(false); benchmarkBtn.setManaged(false);

        modeGroup.selectToggle(null);
        modeChosen = false;
        return grid;
    }

    /**
     * Строит группу кнопок и настроек для сетевых режимов.
     *
     * @return узел сетки сетевых режимов
     */
    private Node buildNetworkButtons() {
        GridPane grid = new GridPane();
        grid.setHgap(6); grid.setVgap(6);

        ToggleButton sendBtn = addToggle(grid, "Отправить", CipherMode.NETWORK_SEND,    modeGroup, 0, 0);
        ToggleButton recvBtn = addToggle(grid, "Получить",  CipherMode.NETWORK_RECEIVE, modeGroup, 1, 0);
        sendBtn.setOpacity(0.85); recvBtn.setOpacity(0.85);

        networkBox = new VBox(6);
        networkBox.setVisible(false); networkBox.setManaged(false); networkBox.setPadding(new Insets(5, 0, 5, 0));

        serverIpLabel = new Label("Ваш IP: " + CipherUtils.getLocalIpAddress());
        serverIpLabel.setStyle("-fx-text-fill: #4caf50; -fx-font-weight: bold; -fx-font-size: 12px;");
        serverIpLabel.setWrapText(true); serverIpLabel.setVisible(false); serverIpLabel.setManaged(false);

        clientIpBox = new HBox(5);
        clientIpBox.setAlignment(Pos.CENTER_LEFT);
        ipAddressField = new ComboBox<>();
        ipAddressField.setPromptText("Выберите IP получателя");
        ipAddressField.setPrefWidth(160);
        ipAddressField.setEditable(true);
        ipAddressField.setStyle("-fx-background-color: #3a3a3a; -fx-text-fill: white;");

        Button findBtn = new Button("Найти");
        findBtn.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-size: 11px;");
        findBtn.setOnAction(e -> {
            findBtn.setDisable(true); findBtn.setText("Поиск...");
            new Thread(() -> {
                List<String> found = controller.discoverNetworkDevices();
                Platform.runLater(() -> {
                    findBtn.setDisable(false); findBtn.setText("Найти");
                    ipAddressField.getItems().setAll(found);
                    if (found.isEmpty()) showAlert("Устройства не найдены.\nВведите IP вручную.");
                    else ipAddressField.show();
                });
            }).start();
        });

        clientIpBox.getChildren().addAll(ipAddressField, findBtn);
        clientIpBox.setVisible(false); clientIpBox.setManaged(false);
        networkBox.getChildren().addAll(serverIpLabel, clientIpBox);
        grid.add(networkBox, 0, 1, 2, 1);
        return grid;
    }

    /**
     * Строит блок кнопок с готовыми (топ-5) шифрами.
     * При выборе пресета автоматически выставляются {@code currentPerm} и {@code currentDiff}.
     *
     * @return узел с кнопками пресетов
     */
    private Node buildPresetButtons() {
        VBox vbox = new VBox(6);
        for (CipherPreset preset : topPresets) {
            ToggleButton btn = new ToggleButton(preset.displayName());
            btn.setToggleGroup(presetGroup);
            btn.setUserData(preset);
            btn.setMaxWidth(Double.MAX_VALUE);
            btn.setStyle("-fx-text-fill: white; -fx-background-color: #444; -fx-alignment: CENTER_LEFT;");

            btn.selectedProperty().addListener((obs, was, is) -> {
                if (is) {
                    currentPerm = preset.perm();
                    currentDiff = preset.diff();
                    isCustomCipherSelected = false;
                    if (customCipherLabel != null) { customCipherLabel.setVisible(false); customCipherLabel.setManaged(false); }
                    btn.setStyle("-fx-text-fill: white; -fx-background-color: #0078d4; -fx-alignment: CENTER_LEFT;");
                } else {
                    btn.setStyle("-fx-text-fill: white; -fx-background-color: #444; -fx-alignment: CENTER_LEFT;");
                }
                updateEnabledState();
            });
            vbox.getChildren().add(btn);
        }

        customCipherLabel = new Label("Выбран свой шифр (см. настройки)");
        customCipherLabel.setStyle("-fx-text-fill: #f0a500; -fx-font-size: 11px; -fx-wrap-text: true;");
        customCipherLabel.setVisible(false); customCipherLabel.setManaged(false);
        vbox.getChildren().add(customCipherLabel);

        advancedBtn = new Button("Расширенные настройки...");
        advancedBtn.setMaxWidth(Double.MAX_VALUE);
        advancedBtn.setStyle("-fx-background-color: #3a3a3a; -fx-text-fill: #ccc; -fx-cursor: hand;");
        advancedBtn.setOnAction(e -> switchToAdvancedScreen());
        advancedBtn.setVisible(false); advancedBtn.setManaged(false);
        vbox.getChildren().add(advancedBtn);
        return vbox;
    }

    /**
     * Строит зону входа: пунктирная рамка, подсказка и кнопка выбора.
     *
     * @return узел зоны входа
     */
    private Node buildDropZone() {
        dropZoneBox = new VBox(8);
        dropZoneBox.setAlignment(Pos.CENTER);
        dropZoneBox.setPrefHeight(120);
        dropZoneBox.setStyle("-fx-border-color: #888; -fx-border-style: dashed; -fx-border-width: 2; -fx-border-radius: 8; -fx-background-color: #3a3a3a; -fx-background-radius: 8;");
        dropHint = new Label("Сначала выберите режим");
        dropHint.setStyle("-fx-text-fill: #ddd; -fx-text-alignment: center;");
        dropHint.setWrapText(true);
        chooseButton = new Button("Выбрать входной файл/папку");
        chooseButton.setDisable(true);
        chooseButton.setOnAction(e -> onChooseInput());
        dropZoneBox.getChildren().addAll(dropHint, chooseButton);

        dropZoneBox.setOnDragOver(event -> {
            if (!modeChosen) { event.consume(); return; }
            if (event.getDragboard().hasFiles()) event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        dropZoneBox.setOnDragDropped(event -> {
            if (!modeChosen) { event.setDropCompleted(false); event.consume(); return; }
            Dragboard db = event.getDragboard();
            if (db.hasFiles()) {
                File f = db.getFiles().get(0);
                CipherMode mode = getSelectedMode();
                if (mode == CipherMode.BENCHMARK) {
                    if (f.isDirectory()) onFolderSelected(f);
                    else if (f.isFile()) onFileSelected(f);
                } else if (isFolderMode()) {
                    if (f.isDirectory()) onFolderSelected(f);
                    else showAlert("В этом режиме нужно перетащить папку");
                } else {
                    if (f.isFile()) onFileSelected(f);
                    else showAlert("Перетащите файл, а не папку");
                }
                event.setDropCompleted(true);
            } else {
                event.setDropCompleted(false);
            }
            event.consume();
        });
        return dropZoneBox;
    }

    /**
     * Строит зону выбора папки результата.
     *
     * @return узел зоны выхода
     */
    private Node buildOutputZone() {
        outputZoneBox = new VBox(8);
        outputZoneBox.setAlignment(Pos.CENTER);
        outputZoneBox.setPrefHeight(100);
        outputZoneBox.setStyle("-fx-border-color: #888; -fx-border-style: dashed; -fx-border-width: 2; -fx-border-radius: 8; -fx-background-color: #3a3a3a; -fx-background-radius: 8;");
        outputHint = new Label("Сначала выберите входной файл/папку");
        outputHint.setStyle("-fx-text-fill: #ddd; -fx-text-alignment: center;");
        outputHint.setWrapText(true);
        chooseOutputButton = new Button("Выбрать папку результата");
        chooseOutputButton.setDisable(true);
        chooseOutputButton.setOnAction(e -> onChooseOutput());
        outputZoneBox.getChildren().addAll(outputHint, chooseOutputButton);

        outputZoneBox.setOnDragOver(event -> {
            if (!modeChosen || !inputChosen) { event.consume(); return; }
            if (event.getDragboard().hasFiles()) event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        outputZoneBox.setOnDragDropped(event -> {
            if (!modeChosen || !inputChosen) { event.setDropCompleted(false); event.consume(); return; }
            Dragboard db = event.getDragboard();
            if (db.hasFiles()) {
                File f = db.getFiles().get(0);
                if (f.isDirectory()) onOutputSelected(f);
                else showAlert("Для результата нужно перетащить папку");
                event.setDropCompleted(true);
            } else {
                event.setDropCompleted(false);
            }
            event.consume();
        });
        return outputZoneBox;
    }

    /**
     * Создаёт кнопку «Запустить».
     *
     * @return узел кнопки
     */
    private Node buildRunButton() {
        runButton = new Button("Запустить");
        runButton.setPrefWidth(Double.MAX_VALUE);
        runButton.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold;");
        runButton.setDisable(true);
        runButton.setOnAction(e -> onRun());
        return runButton;
    }

    /**
     * Строит область предпросмотра с верхней панелью настроек.
     *
     * @return узел области предпросмотра
     */
    private Node buildPreviewArea() {
        BorderPane container = new BorderPane();
        container.setStyle("-fx-background-color: #1e1e1e;");

        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(10, 14, 10, 14));
        topBar.setStyle("-fx-background-color: #252526; -fx-border-color: #3a3a3a; -fx-border-width: 0 0 1 0;");

        previewTitleLabel = new Label("Предпросмотр");
        previewTitleLabel.setStyle("-fx-text-fill: #cccccc; -fx-font-weight: bold; -fx-font-size: 13px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        previewSwitchButton = new ToggleButton("Показать результат");
        previewSwitchButton.setDisable(true);
        previewSwitchButton.setStyle("-fx-text-fill: white; -fx-background-color: #444; -fx-padding: 5 12;");
        previewSwitchButton.selectedProperty().addListener((obs, was, isSelected) -> {
            this.showingResult = isSelected;
            previewSwitchButton.setStyle(isSelected
                    ? "-fx-text-fill: white; -fx-background-color: #0078d4; -fx-padding: 5 12;"
                    : "-fx-text-fill: white; -fx-background-color: #444; -fx-padding: 5 12;");
            updatePreviewDisplay();
        });

        Button settingsButton = new Button("⚙");
        settingsButton.setTooltip(new Tooltip("Настройки папок по умолчанию"));
        settingsButton.setStyle("-fx-text-fill: white; -fx-background-color: #3a3a3a; -fx-font-size: 15px; -fx-padding: 3 10; -fx-cursor: hand;");
        settingsButton.setOnAction(e -> MainViewDialogs.showSettingsDialog(getStage(), this::switchToAdvancedMode));

        topBar.getChildren().addAll(previewTitleLabel, spacer, previewSwitchButton, settingsButton);
        container.setTop(topBar);

        StackPane imagePane = new StackPane(preview);
        imagePane.setStyle("-fx-background-color: #1e1e1e;");
        preview.setPreserveRatio(true);
        preview.fitWidthProperty().bind(imagePane.widthProperty().subtract(20));
        preview.fitHeightProperty().bind(imagePane.heightProperty().subtract(20));
        container.setCenter(imagePane);
        return container;
    }

    /**
     * Создаёт секцию «заголовок + содержимое».
     *
     * @param title   заголовок
     * @param content содержимое под заголовком
     * @return вертикальный контейнер
     */
    private Node section(String title, Node content) {
        Label lbl = new Label(title);
        lbl.setStyle("-fx-text-fill: white; -fx-font-weight: bold;");
        return new VBox(6, lbl, content);
    }

    /**
     * Создаёт кнопку-переключатель и добавляет её в сетку.
     *
     * @param grid   сетка, куда добавить кнопку
     * @param text   подпись кнопки
     * @param value  значение enum
     * @param group  группа (для радио-поведения)
     * @param col    колонка
     * @param row    строка
     * @return созданная кнопка
     */
    private ToggleButton addToggle(GridPane grid, String text, Enum<?> value, ToggleGroup group, int col, int row) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(group);
        btn.setUserData(value);
        btn.setPrefWidth(140);
        btn.setStyle("-fx-text-fill: white; -fx-background-color: #444;");

        btn.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, event -> {
            if (btn.isSelected() && group == modeGroup) event.consume();
        });

        btn.selectedProperty().addListener((obs, was, is) -> {
            if (is) {
                if (group == modeGroup) onOptionSelected(btn);
                btn.setStyle("-fx-text-fill: white; -fx-background-color: #0078d4;");
            } else {
                btn.setStyle("-fx-text-fill: white; -fx-background-color: #444;");
            }
        });
        grid.add(btn, col, row);
        return btn;
    }

    /**
     * Строит группу кнопок выбора источника перестановки.
     *
     * @return сетка кнопок
     */
    private Node buildPermutationButtons() {
        if (permutationGrid != null) return permutationGrid;
        permutationGrid = new GridPane();
        permutationGrid.setHgap(6); permutationGrid.setVgap(6);
        addToggle(permutationGrid, "Мандельброт", PermutationMode.MANDELBROT, permGroup, 0, 0);
        addToggle(permutationGrid, "Жюлиа", PermutationMode.JULIA, permGroup, 1, 0);
        addToggle(permutationGrid, "Кантор", PermutationMode.CANTOR, permGroup, 0, 1);
        addToggle(permutationGrid, "Горящий корабль", PermutationMode.BURNING_SHIP, permGroup, 1, 1);
        addToggle(permutationGrid, "Серпинский", PermutationMode.SIERPINSKI, permGroup, 0, 2);
        addToggle(permutationGrid, "Дракон", PermutationMode.DRAGON, permGroup, 1, 2);
        return permutationGrid;
    }

    /**
     * Строит группу кнопок выбора источника диффузии.
     *
     * @return сетка кнопок
     */
    private Node buildDiffusionButtons() {
        if (diffusionGrid != null) return diffusionGrid;
        diffusionGrid = new GridPane();
        diffusionGrid.setHgap(6); diffusionGrid.setVgap(6);
        addToggle(diffusionGrid, "Логистическая", DiffusionMode.LOGISTIC, diffGroup, 0, 0);
        addToggle(diffusionGrid, "Хенон", DiffusionMode.HENON, diffGroup, 1, 0);
        addToggle(diffusionGrid, "Тент", DiffusionMode.TENT, diffGroup, 0, 1);
        addToggle(diffusionGrid, "Лоренц", DiffusionMode.LORENZ, diffGroup, 1, 1);
        addToggle(diffusionGrid, "Рёсслер", DiffusionMode.ROSSLER, diffGroup, 0, 2);
        addToggle(diffusionGrid, "Арнольд", DiffusionMode.ARNOLD, diffGroup, 1, 2);
        return diffusionGrid;
    }

    /**
     * Программно выделяет кнопку в сетке по её значению.
     *
     * @param grid  сетка с кнопками
     * @param group группа, к которой привязаны кнопки
     * @param value значение, которое нужно выделить
     */
    private void selectToggleByValue(GridPane grid, ToggleGroup group, Enum<?> value) {
        for (Node node : grid.getChildren()) {
            if (node instanceof ToggleButton btn && btn.getUserData() == value) {
                btn.setSelected(true); return;
            }
        }
    }

    /**
     * Обновляет картинку и подписи в области предпросмотра в соответствии с флагом
     * {@link #showingResult} и наличием оригинального / результирующего изображений.
     */
    private void updatePreviewDisplay() {
        if (previewTitleLabel == null || previewSwitchButton == null) return;
        boolean hasOriginal = (originalPreviewImage != null);
        boolean hasResult = (resultPreviewImage != null);
        if (!hasOriginal && !hasResult) {
            preview.setImage(null);
            previewTitleLabel.setText("Предпросмотр");
            previewSwitchButton.setDisable(true);
            previewSwitchButton.setText("Показать результат");
            return;
        }
        previewSwitchButton.setDisable(!(hasOriginal && hasResult));
        if (showingResult && hasResult) {
            preview.setImage(resultPreviewImage);
            previewTitleLabel.setText("Режим: Зашифрованная / обработанная картинка");
            previewSwitchButton.setText("Показать исходную картинку");
        } else if (hasOriginal) {
            preview.setImage(originalPreviewImage);
            previewTitleLabel.setText("Режим: Предпоказ исходной картинки");
            previewSwitchButton.setText("Показать результат");
        }
    }

    /**
     * Очищает кэш оригинального и результирующего изображений.
     */
    private void clearPreviewImages() {
        this.originalPreviewImage = null;
        this.resultPreviewImage = null;
        this.showingResult = false;
        if (previewSwitchButton != null) previewSwitchButton.setSelected(false);
        updatePreviewDisplay();
    }

    // ==========================================================
    //  ЛОГИКА ВЫБОРА ФАЙЛОВ И ЗАПУСКА
    // ==========================================================

    /** Обработчик нажатия «Выбрать входной файл/папку». */
    private void onChooseInput() {
        CipherMode mode = getSelectedMode();
        if (mode == null) { showAlert("Сначала выберите режим работы."); return; }
        if (mode == CipherMode.NETWORK_RECEIVE) { showAlert("В режиме «Получить» входной файл не нужен."); return; }

        if (mode == CipherMode.BENCHMARK) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Бенчмарк"); alert.setHeaderText("Что вы хотите протестировать?");
            ButtonType btnFile = new ButtonType("Одно изображение");
            ButtonType btnFolder = new ButtonType("Папка с изображениями");
            ButtonType btnCancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(btnFile, btnFolder, btnCancel);
            alert.showAndWait().ifPresent(type -> {
                if (type == btnFile) onChooseFile();
                else if (type == btnFolder) onChooseFolder();
            });
        } else if (isFolderMode()) {
            onChooseFolder();
        } else {
            onChooseFile();
        }
    }

    /** Открывает диалог выбора файла с фильтром по поддерживаемым расширениям. */
    private void onChooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите изображение");
        String[] patterns = image_extensions.stream().map(ext -> {
            String clean = ext.trim().toLowerCase();
            if (clean.startsWith("*.")) return clean;
            if (clean.startsWith(".")) return "*" + clean;
            return "*." + clean;
        }).toArray(String[]::new);
        if (patterns.length > 0) {
            FileChooser.ExtensionFilter imgFilter = new FileChooser.ExtensionFilter("Изображения", patterns);
            chooser.getExtensionFilters().add(imgFilter);
            chooser.setSelectedExtensionFilter(imgFilter);
        }
        File f = chooser.showOpenDialog(getStage());
        if (f != null) onFileSelected(f);
    }

    /**Открывает диалог выбора папки с изображениями. */
    private void onChooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку с изображениями");
        File dir = chooser.showDialog(getStage());
        if (dir != null) onFolderSelected(dir);
    }

    /** Открывает диалог выбора папки результата. */
    private void onChooseOutput() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку для результата");
        File dir = chooser.showDialog(getStage());
        if (dir != null) onOutputSelected(dir);
    }

    /**
     * Запоминает выбранный файл и загружает его предпросмотр.
     *
     * @param file входной файл
     */
    private void onFileSelected(File file) {
        this.selectedFile = file; this.inputChosen = true;
        fileLabel.setText("Файл: " + file.getName());
        fileLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        try {
            this.originalPreviewImage = new Image(file.toURI().toString());
            this.resultPreviewImage = null;
            this.showingResult = false;
            if (previewSwitchButton != null) previewSwitchButton.setSelected(false);
            updatePreviewDisplay();
        } catch (Exception ex) { clearPreviewImages(); }
        updateEnabledState();
    }

    /**
     * Запоминает выбранную папку в качестве входа.
     *
     * @param dir папка с изображениями
     */
    private void onFolderSelected(File dir) {
        this.selectedFile = dir; this.inputChosen = true;
        fileLabel.setText("Папка: " + dir.getName());
        fileLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        clearPreviewImages(); updateEnabledState();
    }

    /**
     * Запоминает папку результата.
     *
     * @param dir папка для сохранения
     */
    private void onOutputSelected(File dir) {
        this.outputDir = dir; this.outputChosen = true;
        outputLabel.setText("Результат: " + dir.getName());
        outputLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        updateEnabledState();
    }

    /**
     * Обработчик нажатия «Запустить».
     * Проверяет полноту выбора и публикует {@link #userParams} для worker-потока.
     */
    private void onRun() {
        CipherMode mode = getSelectedMode();
        if (mode == null) { showAlert("Ошибка: режим не распознан."); return; }

        boolean needOutput = (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND);
        boolean needInput = (mode != CipherMode.NETWORK_RECEIVE);
        boolean needMethods = (mode == CipherMode.ENCRYPT || mode == CipherMode.BENCRYPT || mode == CipherMode.NETWORK_SEND);

        if (!modeChosen
                || (needInput && (!inputChosen || selectedFile == null))
                || (needOutput && (!outputChosen || outputDir == null))) {
            showAlert("Выберите режим" + (needInput ? " и входной файл/папку" : "") + (needOutput ? " и папку результата" : ""));
            return;
        }

        if (needMethods && (currentPerm == null || currentDiff == null)) {
            showAlert("Выберите готовый шифр или настройте свой в «Расширенных настройках».");
            return;
        }

        Set<File> skipFiles = Collections.emptySet();
        if (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND && mode != CipherMode.NETWORK_RECEIVE) {
            Set<File> result = FileConflictResolver.resolve(selectedFile, outputDir, mode, getStage());
            if (result == null) return;
            skipFiles = result;
        }

        Map<Class<?>, Object> nextParams = new HashMap<>();
        nextParams.put(CipherMode.class, mode);
        nextParams.put(File[].class, skipFiles.toArray(new File[0]));
        if (currentPerm != null) nextParams.put(PermutationMode.class, currentPerm);
        if (currentDiff != null) nextParams.put(DiffusionMode.class, currentDiff);
        if (selectedFile != null) nextParams.put(File.class, selectedFile);
        if (needOutput && outputDir != null) nextParams.put(java.nio.file.Path.class, outputDir.toPath());

        if (mode == CipherMode.NETWORK_SEND) {
            String ip = "";
            if (ipAddressField != null) {
                String editorText = ipAddressField.getEditor() != null ? ipAddressField.getEditor().getText().trim() : "";
                String value = ipAddressField.getValue();
                ip = !editorText.isEmpty() ? editorText : (value != null ? value.trim() : "");
            }
            if (ip.isEmpty()) {
                showAlert("Введите IP-адрес получателя!\nНажмите «Найти», чтобы автоматически найти устройства в сети.");
                return;
            }
            nextParams.put(String.class, ip);
        }

        userParams = nextParams;
        System.out.println("Запуск режима: " + translate(mode));
    }

    // ==========================================================
    //  УПРАВЛЕНИЕ ДОСТУПНОСТЬЮ
    // ==========================================================

    /**
     * Обновляет состояние всех интерактивных элементов в зависимости
     * от текущего выбора (режим, вход, выход, методы).
     */
    private void updateEnabledState() {
        CipherMode mode = getSelectedMode();
        boolean needOutput = (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND);
        boolean needInput = (mode != CipherMode.NETWORK_RECEIVE);
        boolean needMethods = (mode == CipherMode.ENCRYPT || mode == CipherMode.BENCRYPT || mode == CipherMode.NETWORK_SEND);

        for (javafx.scene.control.Toggle t : presetGroup.getToggles()) {
            if (t instanceof ToggleButton btn) {
                btn.setDisable(!modeChosen || !needMethods);
                btn.setOpacity((!modeChosen || !needMethods) ? 0.4 : 1.0);
            }
        }

        if (dropZoneBox != null) dropZoneBox.setDisable(!modeChosen || !needInput);
        if (chooseButton != null) chooseButton.setDisable(!modeChosen || !needInput);

        if (outputZoneBox != null) {
            outputZoneBox.setVisible(needOutput); outputZoneBox.setManaged(needOutput);
            outputZoneBox.setDisable(!needOutput || !modeChosen);
        }
        if (chooseOutputButton != null) chooseOutputButton.setDisable(!needOutput || !modeChosen);
        if (outputLabel != null) { outputLabel.setVisible(needOutput); outputLabel.setManaged(needOutput); }

        if (dropHint != null) {
            if (!modeChosen) dropHint.setText("Сначала выберите режим");
            else if (mode == CipherMode.NETWORK_RECEIVE) dropHint.setText("Входной файл не требуется — данные придут по сети");
            else if (mode == CipherMode.BENCHMARK) dropHint.setText("Перетащите файл ИЛИ папку сюда\nФорматы: " + String.join(", ", image_extensions));
            else if (isFolderMode()) dropHint.setText("Перетащите папку с изображениями\nФорматы: " + String.join(", ", image_extensions));
            else dropHint.setText("Перетащите файл сюда\nФорматы: " + String.join(", ", image_extensions));
        }

        if (outputHint != null && needOutput) {
            if (!modeChosen) outputHint.setText("Сначала выберите режим");
            else if (mode == CipherMode.NETWORK_RECEIVE) outputHint.setText("Выберите папку для сохранения принятого файла");
            else if (!inputChosen && needInput) outputHint.setText("Сначала выберите входной файл/папку");
            else outputHint.setText("Перетащите папку для результата сюда");
        }

        if (runButton != null) {
            boolean methodsChosen = true;
            if (needMethods) methodsChosen = (currentPerm != null && currentDiff != null);
            boolean outputIsReady = needOutput ? outputChosen : true;
            boolean inputIsReady = needInput ? (inputChosen && selectedFile != null) : true;
            runButton.setDisable(!(modeChosen && inputIsReady && outputIsReady && methodsChosen));
        }
    }

    /**
     * Показывает простое информационное сообщение.
     *
     * @param msg текст сообщения
     */
    private void showAlert(String msg) {
        new Alert(Alert.AlertType.INFORMATION, msg).showAndWait();
    }

    /**
     * @return текущий {@link Stage} (для диалогов выбора файлов/папок)
     */
    private Stage getStage() {
        return (Stage) root.getScene().getWindow();
    }
}