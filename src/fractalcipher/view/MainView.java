package fractalcipher.view;

import fractalcipher.config.AppSettings;
import fractalcipher.config.CipherMode;
import fractalcipher.config.DiffusionMode;
import fractalcipher.config.PermutationMode;
import fractalcipher.utils.CipherUtils;
import fractalcipher.utils.AppLogger;
import fractalcipher.controller.CipherController;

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
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/**
 * Главный экран приложения (JavaFX): выбор режима, методов и файлов,
 * предпросмотр с переключением «Оригинал / Результат», настройки папок
 * по умолчанию и кнопка «Запустить».
 * <p>
 * <b>Как MainView общается с контроллером.</b> Напрямую — никак.
 * При нажатии «Запустить» создаётся <i>новый</i> объект {@code Map}
 * и публикуется через статическое поле {@link #getUserParams()}.
 * Worker-поток в {@link fractalcipher.run.Main} замечает смену ссылки
 * и вызывает {@link fractalcipher.controller.CipherController#processSelection}.
 * Обратно готовый файл изображения возвращается через метод
 * {@link #onOperationCompleted(File)}.
 * </p>
 * <p>
 * <b>Структура словаря {@code userParams}:</b>
 * </p>
 * <ul>
 *   <li>{@code CipherMode.class} → выбранный режим;</li>
 *   <li>{@code PermutationMode.class} → выбранный фрактал
 *       (только для режимов шифрования);</li>
 *   <li>{@code DiffusionMode.class} → выбранная карта
 *       (только для режимов шифрования);</li>
 *   <li>{@code File.class} → входной файл или папка;</li>
 *   <li>{@code Path.class} → папка результата (не нужна в бенчмарке);</li>
 *   <li>{@code File[].class} → исходные файлы, которые пользователь
 *       решил ПРОПУСТИТЬ при конфликте имён (пустой массив — заменять всё).</li>
 * </ul>
 *
 * @author FractalCipher Team
 * @see fractalcipher.run.Main
 * @see fractalcipher.controller.CipherController
 * @see AppSettings
 */
public class MainView {

    private final CipherController controller; // <-- Ссылка на контроллер

    /**
     * Корневой контейнер экрана.
     */
    private final BorderPane root = new BorderPane();

    /** Основной экран (с превью и пресетами). */
    private Node mainScreenNode;
    /** Экран расширенных настроек (полный список алгоритмов). */
    private Node advancedScreenNode;

    /**
     * Область предпросмотра выбранного или результирующего изображения.
     */
    private final ImageView preview = new ImageView();

    /**
     * Кэш исходного изображения (для переключения режима предпросмотра).
     */
    private Image originalPreviewImage;
    /**
     * Кэш результирующего изображения после шифрования/расшифровки.
     */
    private Image resultPreviewImage;
    /**
     * Флаг: сейчас в области предпросмотра отображается результат ({@code true}) или оригинал ({@code false}).
     */
    private boolean showingResult = false;
    /**
     * Кнопка-переключатель режима предпросмотра («Оригинал / Результат»).
     */
    private ToggleButton previewSwitchButton;
    /**
     * Подпись текущего режима в верхней панели предпросмотра.
     */
    private Label previewTitleLabel;

    // текущее состояние выбора
    /**
     * Выбранный входной файл или папка.
     */
    private File selectedFile;
    /**
     * Выбранная папка результата.
     */
    private File outputDir;
    /**
     * Флаг: режим выбран (блокирует зону входа до этого момента).
     */
    private boolean modeChosen = false;
    /**
     * Флаг: входной файл/папка выбраны.
     */
    private boolean inputChosen = false;
    /**
     * Флаг: папка результата выбрана.
     */
    private boolean outputChosen = false;

    /**
     * Группа кнопок режима.
     */
    private final ToggleGroup modeGroup = new ToggleGroup();
    /**
     * Группа кнопок источника перестановки.
     */
    private final ToggleGroup permGroup = new ToggleGroup();
    /**
     * Группа кнопок источника диффузии.
     */
    private final ToggleGroup diffGroup = new ToggleGroup();

    /**
     * Группа кнопок пресетов (готовых шифров).
     */
    private final ToggleGroup presetGroup = new ToggleGroup();

    /** Кнопка бенчмарка (скрыта в обычном режиме). */
    private ToggleButton benchmarkBtn;
    /** Кнопка расширенных настроек (скрыта в обычном режиме). */
    private Button advancedBtn;
    /** Кнопка возврата из режима разработчика. */
    private Button backBtn;
    /** Заголовок «Режим разработчика». */
    private Label devLabel;
    /**
     * Текущий выбранный алгоритм перестановки.
     */
    private PermutationMode currentPerm = null;
    /**
     * Текущий выбранный алгоритм диффузии.
     */
    private DiffusionMode currentDiff = null;
    /**
     * Флаг: выбран кастомный шифр (через расширенные настройки), а не пресет.
     */
    private boolean isCustomCipherSelected = false;
    /**
     * Метка, показывающая выбранный кастомный шифр.
     */
    private Label customCipherLabel;

    /**
     * Метка под зоной входа: показывает выбранный файл/папку.
     */
    private final Label fileLabel = new Label("Файл не выбран");
    /**
     * Метка под зоной выхода: показывает выбранную папку результата.
     */
    private final Label outputLabel = new Label("Папка результата не выбрана");
    /**
     * Поддерживаемые расширения изображений (для FileChooser и подсказок).
     */
    private final List<String> image_extensions = fractalcipher.domain.Image.getImageExtensions();

    // ссылки на элементы, чтобы управлять их доступностью
    /**
     * Сетка кнопок перестановки — для управления доступностью.
     */
    private GridPane permutationGrid;
    /**
     * Сетка кнопок диффузии — для управления доступностью.
     */
    private GridPane diffusionGrid;
    /**
     * Кнопка «Запустить».
     */
    private Button runButton;
    /**
     * Подсказка в зоне входа.
     */
    private Label dropHint;
    /**
     * Кнопка выбора входного файла/папки.
     */
    private Button chooseButton;
    /**
     * Контейнер зоны входа (для drag&drop и disable).
     */
    private VBox dropZoneBox;

    /**
     * Подсказка в зоне выхода.
     */
    private Label outputHint;
    /**
     * Кнопка выбора папки результата.
     */
    private Button chooseOutputButton;
    /**
     * Контейнер зоны выхода.
     */
    private VBox outputZoneBox;

    // Поля для сетевых режимов
    private VBox networkBox;
    private Label serverIpLabel;
    private HBox clientIpBox;
    private ComboBox<String> ipAddressField; // <-- Меняем на ComboBox

    /**
     * СЛОВАРЬ "КНОПКА → ЗНАЧЕНИЕ", который строится при нажатии «Запустить».
     */
    private final Map<ToggleButton, Enum<?>> selectionByButton = new HashMap<>();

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

    /**
     * Обработчики выбора — сейчас только пишут в консоль (для отладки UI).
     */
    private final Map<Enum<?>, Consumer<Enum<?>>> handlers = new HashMap<>();

    /**
     * Внутренний класс для готового шифра (пресета).
     */
    private record CipherPreset(String displayName, PermutationMode perm, DiffusionMode diff) {
    }

    /**
     * Топ-5 комбинаций по результатам исследования.
     */
    private final List<CipherPreset> topPresets = List.of(
            new CipherPreset("1. Burning ship + Logistic", PermutationMode.BURNING_SHIP, DiffusionMode.LOGISTIC),
            new CipherPreset("2. Mandelbrot + Logistic", PermutationMode.MANDELBROT, DiffusionMode.LOGISTIC),
            new CipherPreset("3. Burning ship + Arnold", PermutationMode.BURNING_SHIP, DiffusionMode.ARNOLD),
            new CipherPreset("4. Julia + Logistic", PermutationMode.JULIA, DiffusionMode.LOGISTIC),
            new CipherPreset("5. Julia + Arnold", PermutationMode.JULIA, DiffusionMode.ARNOLD)
    );

    /**
     * Создаёт экран: регистрирует обработчики, строит левую колонку
     * и область предпросмотра с верхней панелью настроек и переключения.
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
     * @return корневой узел для помещения в {@link javafx.scene.Scene}
     */
    public Parent getRoot() {
        return root;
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

    // ==========================================================
    //  ПЕРЕВОДЫ
    // ==========================================================

    private static String translate(CipherMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case ENCRYPT -> "Шифрование";
            case DECRYPT -> "Расшифровка";
            case BENCHMARK -> "Бенчмарк";
            case BENCRYPT -> "Шифрование папки";
            case BENDECRYPT -> "Расшифровка папки";
            case NETWORK_SEND -> "Отправить по сети";
            case NETWORK_RECEIVE -> "Получить по сети";
        };
    }

    private static String translate(PermutationMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case MANDELBROT -> "Мандельброт";
            case JULIA -> "Жюлиа";
            case CANTOR -> "Кантор";
            case BURNING_SHIP -> "Горящий корабль";
            case SIERPINSKI -> "Серпинский";
            case DRAGON -> "Дракон";
        };
    }

    private static String translate(DiffusionMode mode) {
        if (mode == null) return "—";
        return switch (mode) {
            case LOGISTIC -> "Логистическая";
            case HENON -> "Хенон";
            case TENT -> "Тент";
            case LORENZ -> "Лоренц";
            case ROSSLER -> "Рёсслер";
            case ARNOLD -> "Арнольд";
            case NULL -> "Нет";
        };
    }

    private static String translateAny(Enum<?> value) {
        if (value instanceof CipherMode m) return translate(m);
        if (value instanceof PermutationMode m) return translate(m);
        if (value instanceof DiffusionMode m) return translate(m);
        return String.valueOf(value);
    }

    // ==========================================================
    //  РЕГИСТРАЦИЯ ОБРАБОТЧИКОВ
    // ==========================================================

    /**
     * Регистрирует обработчики выбора. Сейчас каждый обработчик
     * просто пишет выбранное значение в консоль — полезно для отладки UI.
     * Тексты берутся из {@link #translateAny(Enum)}, а не из enum-ов —
     * это убирает русские подписи из доменного слоя.
     */
    private void registerHandlers() {
        for (CipherMode m : CipherMode.values()) {
            handlers.put(m, key -> System.out.println("Режим: " + translate(m)));
        }
        for (PermutationMode m : PermutationMode.values()) {
            handlers.put(m, key -> System.out.println("Перестановка: " + translate(m)));
        }
        for (DiffusionMode m : DiffusionMode.values()) {
            handlers.put(m, key -> System.out.println("Диффузия: " + translate(m)));
        }
    }

    // ==========================================================
    //  ОБЩИЙ СЛУШАТЕЛЬ
    // ==========================================================

    /**
     * Реакция на выбор любой кнопки (режим / перестановка / диффузия).
     * Если выбрано новое значение {@link CipherMode}, сбрасывает
     * входной файл, выходную папку и предпросмотр: они зависят от режима
     * (для бенчмарка нужен любой вход, для пакетного — папка), и
     * «старый» выбор может стать несовместимым.
     *
     * @param btn нажатая кнопка (её {@code getUserData()} — значение enum)
     */
    private void onOptionSelected(ToggleButton btn) {
        Object key = btn.getUserData();
        if (!(key instanceof Enum<?> enumKey)) return;

        Consumer<Enum<?>> handler = handlers.get(enumKey);
        if (handler != null) handler.accept(enumKey);
        else System.out.println("Нет обработчика для: " + enumKey);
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
                // Получатель видит свой IP, Отправитель — поле для ввода чужого
                serverIpLabel.setVisible(isReceiver);
                serverIpLabel.setManaged(isReceiver);
                clientIpBox.setVisible(isSender);
                clientIpBox.setManaged(isSender);
            }
        }
        updateEnabledState();
    }

    // ==========================================================
    //  ГЕТТЕРЫ И УТИЛИТЫ
    // ==========================================================

    private CipherMode getSelectedMode() {
        if (modeGroup.getSelectedToggle() instanceof ToggleButton btn) {
            return (CipherMode) btn.getUserData();
        }
        return null;
    }

    private boolean isFolderMode() {
        CipherMode m = getSelectedMode();
        return m == CipherMode.BENCRYPT || m == CipherMode.BENDECRYPT;
    }


    // ==========================================================
    //  ЛЕВАЯ КОЛОНКА
    // ==========================================================

    private Node buildSidebar() {
        VBox sidebar = new VBox(12);
        sidebar.setPadding(new Insets(12));
        sidebar.setPrefWidth(320);
        sidebar.setStyle("-fx-background-color: #2b2b2b;");

        // --- Элементы, которые появляются ТОЛЬКО в режиме разработчика ---
        backBtn = new Button("← Вернуться в обычный режим");
        backBtn.setMaxWidth(Double.MAX_VALUE);
        backBtn.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        backBtn.setOnAction(e -> switchToNormalMode());
        backBtn.setVisible(false);
        backBtn.setManaged(false);

        devLabel = new Label("РЕЖИМ РАЗРАБОТЧИКА");
        devLabel.setStyle("-fx-text-fill: #f0a500; -fx-font-weight: bold; -fx-font-size: 14px;");
        devLabel.setMaxWidth(Double.MAX_VALUE);
        devLabel.setAlignment(Pos.CENTER);
        devLabel.setVisible(false);
        devLabel.setManaged(false);
        // -----------------------------------------------------------------

        sidebar.getChildren().addAll(
                backBtn,
                devLabel,
                buildDropZone(),
                fileLabel,
                new Separator(),
                section("Режим", buildModeButtons()),
                section("Готовый шифр", buildPresetButtons()),
                new Separator(),
                buildOutputZone(),
                outputLabel,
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
     * Собирает основной экран приложения из левой панели и области предпросмотра.
     */
    private Node buildMainScreen() {
        BorderPane mainPane = new BorderPane();
        mainPane.setLeft(buildSidebar());
        mainPane.setCenter(buildPreviewArea());
        return mainPane;
    }

    /**
     * Создает полноценный экран расширенных настроек.
     */
    private Node buildAdvancedScreen() {
        BorderPane pane = new BorderPane();
        pane.setStyle("-fx-background-color: #1e1e1e;");

        // Верхняя панель с кнопками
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
                    customCipherLabel.setVisible(true);
                    customCipherLabel.setManaged(true);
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

        // Центральная часть
        buildPermutationButtons();
        buildDiffusionButtons();

        // Восстанавливаем выделение, если алгоритмы уже были выбраны
        if (currentPerm != null && currentDiff != null) {
            selectToggleByValue(permutationGrid, permGroup, currentPerm);
            selectToggleByValue(diffusionGrid, diffGroup, currentDiff);
        }

        VBox content = new VBox(20);
        content.setPadding(new Insets(30));
        content.setAlignment(Pos.TOP_LEFT);

        Label permLabel = new Label("Источник перестановки:");
        permLabel.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");

        Label diffLabel = new Label("Источник диффузии:");
        diffLabel.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");

        content.getChildren().addAll(permLabel, permutationGrid, diffLabel, diffusionGrid);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #1e1e1e;");
        pane.setCenter(scroll);

        return pane;
    }

    /**
     * Вспомогательный метод для программного выделения кнопки в сетке по её значению.
     *
     * @param grid  сетка с кнопками
     * @param group группа, к которой привязаны кнопки
     * @param value значение, которое нужно выделить
     */
    private void selectToggleByValue(GridPane grid, ToggleGroup group, Enum<?> value) {
        for (Node node : grid.getChildren()) {
            if (node instanceof ToggleButton btn && btn.getUserData() == value) {
                btn.setSelected(true);
                return;
            }
        }
    }

    /**
     * Создаёт секцию «заголовок + содержимое».
     *
     * @param title   заголовок (белый, жирный)
     * @param content содержимое под заголовком
     * @return вертикальный контейнер
     */
    private VBox section(String title, Node content) {
        Label lbl = new Label(title);
        lbl.setStyle("-fx-text-fill: white; -fx-font-weight: bold;");
        return new VBox(6, lbl, content);
    }

    // ==========================================================
    //  ПРЕСЕТЫ И РАСШИРЕННЫЕ НАСТРОЙКИ
    // ==========================================================

    /**
     * Строит блок кнопок с готовыми (топ-5) шифрами.
     * При выборе пресета автоматически выставляются {@code currentPerm} и {@code currentDiff}.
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
                    if (customCipherLabel != null) {
                        customCipherLabel.setVisible(false);
                        customCipherLabel.setManaged(false);
                    }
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
        customCipherLabel.setVisible(false);
        customCipherLabel.setManaged(false);
        vbox.getChildren().add(customCipherLabel);

        // Кнопка расширенных настроек (скрыта по умолчанию)
        advancedBtn = new Button("Расширенные настройки...");
        advancedBtn.setMaxWidth(Double.MAX_VALUE);
        advancedBtn.setStyle("-fx-background-color: #3a3a3a; -fx-text-fill: #ccc; -fx-cursor: hand;");

        // ВМЕСТО showAdvancedDialog() ТЕПЕРЬ ПЕРЕКЛЮЧАЕМ ЭКРАН:
        advancedBtn.setOnAction(e -> switchToAdvancedScreen());

        advancedBtn.setVisible(false);
        advancedBtn.setManaged(false);
        vbox.getChildren().add(advancedBtn);

        return vbox;
    }

    /**
     * Переключает интерфейс в режим разработчика.
     * Показывает кнопку бенчмарка, расширенные настройки и кнопку "Назад".
     */
    private void switchToAdvancedMode() {
        backBtn.setVisible(true);
        backBtn.setManaged(true);
        devLabel.setVisible(true);
        devLabel.setManaged(true);
        benchmarkBtn.setVisible(true);
        benchmarkBtn.setManaged(true);
        advancedBtn.setVisible(true);
        advancedBtn.setManaged(true);
        updateEnabledState();
    }

    /**
     * Возвращает интерфейс в обычный режим.
     * Скрывает бенчмарк, расширенные настройки и кнопку "Назад".
     * Если был выбран Бенчмарк, сбрасывает режим.
     */
    private void switchToNormalMode() {
        // Если был выбран Бенчмарк, его нужно сбросить, так как кнопка исчезает
        if (getSelectedMode() == CipherMode.BENCHMARK) {
            modeGroup.selectToggle(null);
            modeChosen = false;
            inputChosen = false;
            outputChosen = false;
            selectedFile = null;
            outputDir = null;
            fileLabel.setText("Файл не выбран");
            outputLabel.setText("Папка результата не выбрана");
            clearPreviewImages();
        }

        backBtn.setVisible(false);
        backBtn.setManaged(false);
        devLabel.setVisible(false);
        devLabel.setManaged(false);
        benchmarkBtn.setVisible(false);
        benchmarkBtn.setManaged(false);
        advancedBtn.setVisible(false);
        advancedBtn.setManaged(false);
        updateEnabledState();
    }

    // ==========================================================
    //  ЗОНА DRAG & DROP (ВХОД)
    // ==========================================================

    private Node buildDropZone() {
        dropZoneBox = new VBox(8);
        dropZoneBox.setAlignment(Pos.CENTER);
        dropZoneBox.setPrefHeight(120);
        dropZoneBox.setStyle(
                "-fx-border-color: #888; -fx-border-style: dashed; " +
                        "-fx-border-width: 2; -fx-border-radius: 8; " +
                        "-fx-background-color: #3a3a3a; -fx-background-radius: 8;"
        );
        dropHint = new Label("Сначала выберите режим");
        dropHint.setStyle("-fx-text-fill: #ddd; -fx-text-alignment: center;");
        dropHint.setWrapText(true);
        chooseButton = new Button("Выбрать входной файл/папку");
        chooseButton.setDisable(true);
        chooseButton.setOnAction(e -> onChooseInput());
        dropZoneBox.getChildren().addAll(dropHint, chooseButton);

        dropZoneBox.setOnDragOver(event -> {
            if (!modeChosen) {
                event.consume();
                return;
            }
            if (event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        dropZoneBox.setOnDragDropped(event -> {
            if (!modeChosen) {
                event.setDropCompleted(false);
                event.consume();
                return;
            }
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

    // ==========================================================
    //  ЗОНА ВЫБОРА ПАПКИ РЕЗУЛЬТАТА
    // ==========================================================

    private Node buildOutputZone() {
        outputZoneBox = new VBox(8);
        outputZoneBox.setAlignment(Pos.CENTER);
        outputZoneBox.setPrefHeight(100);
        outputZoneBox.setStyle(
                "-fx-border-color: #888; -fx-border-style: dashed; " +
                        "-fx-border-width: 2; -fx-border-radius: 8; " +
                        "-fx-background-color: #3a3a3a; -fx-background-radius: 8;"
        );
        outputHint = new Label("Сначала выберите входной файл/папку");
        outputHint.setStyle("-fx-text-fill: #ddd; -fx-text-alignment: center;");
        outputHint.setWrapText(true);
        chooseOutputButton = new Button("Выбрать папку результата");
        chooseOutputButton.setDisable(true);
        chooseOutputButton.setOnAction(e -> onChooseOutput());
        outputZoneBox.getChildren().addAll(outputHint, chooseOutputButton);

        outputZoneBox.setOnDragOver(event -> {
            if (!modeChosen || !inputChosen) {
                event.consume();
                return;
            }
            if (event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        outputZoneBox.setOnDragDropped(event -> {
            if (!modeChosen || !inputChosen) {
                event.setDropCompleted(false);
                event.consume();
                return;
            }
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

    // ==========================================================
    //  ГРУППЫ КНОПОК
    // ==========================================================

    private Node buildModeButtons() {
        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);

        addToggle(grid, "Шифрование",     CipherMode.ENCRYPT,    modeGroup, 0, 0);
        addToggle(grid, "Расшифровка",    CipherMode.DECRYPT,    modeGroup, 1, 0);

        // Создаем кнопку бенчмарка и прячем её
        benchmarkBtn = addToggle(grid, "Бенчмарк", CipherMode.BENCHMARK, modeGroup, 0, 2);
        benchmarkBtn.setVisible(false);
        benchmarkBtn.setManaged(false);

        addToggle(grid, "Шифр. папки",    CipherMode.BENCRYPT,   modeGroup, 0, 1);
        addToggle(grid, "Расшиф. папки",  CipherMode.BENDECRYPT, modeGroup, 1, 1);

        Separator sep = new Separator();
        sep.setPadding(new Insets(10, 0, 5, 0));
        grid.add(sep, 0, 3, 2, 1);

        Label netLabel = new Label("Обмен по сети (в разработке)");
        netLabel.setStyle("-fx-text-fill: #f0a500; -fx-font-size: 11px; -fx-padding: 2 0 2 0;");
        grid.add(netLabel, 0, 4, 2, 1);

        ToggleButton sendBtn = addToggle(grid, "Отправить", CipherMode.NETWORK_SEND,    modeGroup, 0, 5);
        ToggleButton recvBtn = addToggle(grid, "Получить",  CipherMode.NETWORK_RECEIVE, modeGroup, 1, 5);

        sendBtn.setTooltip(new Tooltip("Зашифровать изображение и отправить его на указанный IP"));
        recvBtn.setTooltip(new Tooltip("Показать ваш IP и ждать, пока вам отправят файл"));
        sendBtn.setOpacity(0.85);
        recvBtn.setOpacity(0.85);

        networkBox = new VBox(6);
        networkBox.setVisible(false);
        networkBox.setManaged(false);
        networkBox.setPadding(new Insets(5, 0, 5, 0));

        serverIpLabel = new Label("Ваш IP: " + CipherUtils.getLocalIpAddress());
        serverIpLabel.setStyle("-fx-text-fill: #4caf50; -fx-font-weight: bold; -fx-font-size: 12px;");
        serverIpLabel.setWrapText(true);
        serverIpLabel.setVisible(false);
        serverIpLabel.setManaged(false);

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
            findBtn.setDisable(true);
            findBtn.setText("Поиск...");
            new Thread(() -> {
                List<String> found = controller.discoverNetworkDevices();
                javafx.application.Platform.runLater(() -> {
                    findBtn.setDisable(false);
                    findBtn.setText("Найти");
                    ipAddressField.getItems().setAll(found);
                    if (found.isEmpty()) showAlert("Устройства не найдены.\nВведите IP вручную.");
                    else ipAddressField.show();
                });
            }).start();
        });

        clientIpBox.getChildren().addAll(ipAddressField, findBtn);
        clientIpBox.setVisible(false);
        clientIpBox.setManaged(false);

        networkBox.getChildren().addAll(serverIpLabel, clientIpBox);
        grid.add(networkBox, 0, 6, 2, 1);

        modeGroup.selectToggle(null);
        modeChosen = false;
        return grid;
    }

    /**
     * Строит группу кнопок выбора источника перестановки.
     * (Используется в модальном окне расширенных настроек).
     */
    private Node buildPermutationButtons() {
        if (permutationGrid != null) return permutationGrid;
        permutationGrid = new GridPane();
        permutationGrid.setHgap(6);
        permutationGrid.setVgap(6);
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
     * (Используется в модальном окне расширенных настроек).
     */
    private Node buildDiffusionButtons() {
        if (diffusionGrid != null) return diffusionGrid;
        diffusionGrid = new GridPane();
        diffusionGrid.setHgap(6);
        diffusionGrid.setVgap(6);
        addToggle(diffusionGrid, "Логистическая", DiffusionMode.LOGISTIC, diffGroup, 0, 0);
        addToggle(diffusionGrid, "Хенон", DiffusionMode.HENON, diffGroup, 1, 0);
        addToggle(diffusionGrid, "Тент", DiffusionMode.TENT, diffGroup, 0, 1);
        addToggle(diffusionGrid, "Лоренц", DiffusionMode.LORENZ, diffGroup, 1, 1);
        addToggle(diffusionGrid, "Рёсслер", DiffusionMode.ROSSLER, diffGroup, 0, 2);
        addToggle(diffusionGrid, "Арнольд", DiffusionMode.ARNOLD, diffGroup, 1, 2);
        addToggle(diffusionGrid, "Нет", DiffusionMode.NULL, diffGroup, 0, 3);
        return diffusionGrid;
    }

    private ToggleButton addToggle(GridPane grid, String text, Enum<?> value,
                                   ToggleGroup group, int col, int row) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(group);
        btn.setUserData(value);
        btn.setPrefWidth(140);
        btn.setStyle("-fx-text-fill: white; -fx-background-color: #444;");

        btn.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, event -> {
            if (btn.isSelected() && group == modeGroup) {
                event.consume();
            }
        });

        btn.selectedProperty().addListener((obs, was, is) -> {
            if (is) {
                if (group == modeGroup) {
                    onOptionSelected(btn);
                }
                btn.setStyle("-fx-text-fill: white; -fx-background-color: #0078d4;");
            } else {
                btn.setStyle("-fx-text-fill: white; -fx-background-color: #444;");
            }
        });

        grid.add(btn, col, row);
        return btn;
    }

    // ==========================================================
    //  КНОПКА "ЗАПУСТИТЬ"
    // ==========================================================

    private Node buildRunButton() {
        runButton = new Button("Запустить");
        runButton.setPrefWidth(Double.MAX_VALUE);
        runButton.setStyle("-fx-background-color: #0078d4; -fx-text-fill: white; -fx-font-weight: bold;");
        runButton.setDisable(true);
        runButton.setOnAction(e -> onRun());
        return runButton;
    }

    // ==========================================================
    //  ОБЛАСТЬ ПРЕДПРОСМОТРА
    // ==========================================================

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
        settingsButton.setStyle(
                "-fx-text-fill: white; -fx-background-color: #3a3a3a; " +
                        "-fx-font-size: 15px; -fx-padding: 3 10; -fx-cursor: hand;"
        );
        settingsButton.setOnAction(e -> showSettingsDialog());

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

    private void clearPreviewImages() {
        this.originalPreviewImage = null;
        this.resultPreviewImage = null;
        this.showingResult = false;
        if (previewSwitchButton != null) previewSwitchButton.setSelected(false);
        updatePreviewDisplay();
    }

    // ==========================================================
    //  ДИАЛОГ НАСТРОЕК
    // ==========================================================

    private void showSettingsDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(getStage());
        dialog.setTitle("Настройки");
        dialog.setHeaderText("Папки по умолчанию для сохранения результатов");

        ButtonType saveBtnType   = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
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
            File dir = chooseDirectory("CSV", chosenCsv[0]);
            if (dir != null) {
                chosenCsv[0] = dir.toPath();
                csvField.setText(dir.getAbsolutePath());
            }
        });
        Button resetCsv = new Button("Сброс");
        resetCsv.setOnAction(e -> {
            chosenCsv[0] = null;
            csvField.setText(Path.of("benchmarks").toAbsolutePath().toString());
        });

        Button browseKeys = new Button("Обзор...");
        browseKeys.setOnAction(e -> {
            File dir = chooseDirectory("Keys", chosenKeys[0]);
            if (dir != null) {
                chosenKeys[0] = dir.toPath();
                keysField.setText(dir.getAbsolutePath());
            }
        });
        Button resetKeys = new Button("Сброс");
        resetKeys.setOnAction(e -> {
            chosenKeys[0] = null;
            keysField.clear();
        });

        Button browseLogs = new Button("Обзор...");
        browseLogs.setOnAction(e -> {
            File dir = chooseDirectory("Logs", chosenLogs[0]);
            if (dir != null) {
                chosenLogs[0] = dir.toPath();
                logsField.setText(dir.getAbsolutePath());
            }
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
        grid.add(csvField, 1, 0);
        grid.add(browseCsv, 2, 0);
        grid.add(resetCsv, 3, 0);
        grid.add(new Label("Папка для ключей:"), 0, 1);
        grid.add(keysField, 1, 1);
        grid.add(browseKeys, 2, 1);
        grid.add(resetKeys, 3, 1);
        grid.add(new Label("Папка для логов:"), 0, 2);
        grid.add(logsField, 1, 2);
        grid.add(browseLogs, 2, 2);
        grid.add(resetLogs, 3, 2);

        dialog.getDialogPane().setContent(grid);

        // Вместо старого setContent(grid) делаем так:
        Button devModeBtn = new Button("🛠 Режим разработчика (Бенчмарк и все алгоритмы)");
        devModeBtn.setMaxWidth(Double.MAX_VALUE);
        devModeBtn.setStyle("-fx-background-color: #f0a500; -fx-text-fill: black; -fx-font-weight: bold; -fx-cursor: hand;");
        devModeBtn.setOnAction(e -> {
            dialog.close();
            switchToAdvancedMode();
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

    private File chooseDirectory(String title, Path initialPath) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        if (initialPath != null && initialPath.toFile().isDirectory()) {
            chooser.setInitialDirectory(initialPath.toFile());
        }
        return chooser.showDialog(getStage());
    }

    // ==========================================================
    //  ЛОГИКА ВЫБОРА ФАЙЛОВ
    // ==========================================================

    private void onChooseInput() {
        CipherMode mode = getSelectedMode();
        if (mode == null) {
            showAlert("Сначала выберите режим работы.");
            return;
        }

        if (mode == CipherMode.NETWORK_RECEIVE) {
            showAlert("В режиме «Получить» входной файл не нужен — данные придут по сети.");
            return;
        }

        if (mode == CipherMode.BENCHMARK) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Бенчмарк");
            alert.setHeaderText("Что вы хотите протестировать?");
            ButtonType btnFile = new ButtonType("Одно изображение");
            ButtonType btnFolder = new ButtonType("Папка с изображениями");
            ButtonType btnCancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(btnFile, btnFolder, btnCancel);
            alert.showAndWait().ifPresent(type -> {
                if (type == btnFile) onChooseFile();
                else if (type == btnFolder) onChooseFolder();
            });
        } else if (mode == CipherMode.BENCRYPT || mode == CipherMode.BENDECRYPT) {
            onChooseFolder();
        } else {
            onChooseFile();
        }
    }

    private void onChooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите изображение");
        String[] patterns = image_extensions.stream()
                .map(ext -> {
                    String clean = ext.trim().toLowerCase();
                    if (clean.startsWith("*.")) return clean;
                    if (clean.startsWith(".")) return "*" + clean;
                    return "*." + clean;
                })
                .toArray(String[]::new);
        if (patterns.length > 0) {
            FileChooser.ExtensionFilter imgFilter = new FileChooser.ExtensionFilter("Изображения", patterns);
            chooser.getExtensionFilters().add(imgFilter);
            chooser.setSelectedExtensionFilter(imgFilter);
        }
        File f = chooser.showOpenDialog(getStage());
        if (f != null) onFileSelected(f);
    }

    private void onChooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку с изображениями");
        File dir = chooser.showDialog(getStage());
        if (dir != null) onFolderSelected(dir);
    }

    private void onChooseOutput() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку для результата");
        File dir = chooser.showDialog(getStage());
        if (dir != null) onOutputSelected(dir);
    }

    private void onFileSelected(File file) {
        this.selectedFile = file;
        this.inputChosen = true;
        fileLabel.setText("Файл: " + file.getName());
        fileLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        try {
            this.originalPreviewImage = new Image(file.toURI().toString());
            this.resultPreviewImage = null;
            this.showingResult = false;
            if (previewSwitchButton != null) previewSwitchButton.setSelected(false);
            updatePreviewDisplay();
        } catch (Exception ex) {
            clearPreviewImages();
        }
        updateEnabledState();
    }

    private void onFolderSelected(File dir) {
        this.selectedFile = dir;
        this.inputChosen = true;
        fileLabel.setText("Папка: " + dir.getName());
        fileLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        clearPreviewImages();
        updateEnabledState();
    }

    private void onOutputSelected(File dir) {
        this.outputDir = dir;
        this.outputChosen = true;
        outputLabel.setText("Результат: " + dir.getName());
        outputLabel.setStyle("-fx-text-fill: #9ad; -fx-wrap-text: true;");
        updateEnabledState();
    }

    private void onRun() {
        CipherMode mode = getSelectedMode();
        if (mode == null) {
            showAlert("Ошибка: режим не распознан.");
            return;
        }

        boolean needOutput = (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND);
        boolean needInput = (mode != CipherMode.NETWORK_RECEIVE);
        boolean needMethods = (mode == CipherMode.ENCRYPT || mode == CipherMode.BENCRYPT || mode == CipherMode.NETWORK_SEND);

        if (!modeChosen
                || (needInput && (!inputChosen || selectedFile == null))
                || (needOutput && (!outputChosen || outputDir == null))) {
            showAlert("Выберите режим" + (needInput ? " и входной файл/папку" : "")
                    + (needOutput ? " и папку результата" : ""));
            return;
        }

        if (needMethods) {
            if (currentPerm == null || currentDiff == null) {
                showAlert("Выберите готовый шифр или настройте свой в «Расширенных настройках».");
                return;
            }
        }

        Set<File> skipFiles = Collections.emptySet();
        if (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND && mode != CipherMode.NETWORK_RECEIVE) {
            Set<File> result = resolveConflicts(mode);
            if (result == null) {
                AppLogger.warning("Запуск режима " + mode + " отменён пользователем из-за конфликтов имён.");
                return;
            }
            skipFiles = result;
        }

        Map<Class<?>, Object> nextParams = new HashMap<>();
        nextParams.put(CipherMode.class, mode);
        nextParams.put(File[].class, skipFiles.toArray(new File[0]));

        // Используем сохраненные currentPerm и currentDiff вместо чтения из групп
        if (currentPerm != null) nextParams.put(PermutationMode.class, currentPerm);
        if (currentDiff != null) nextParams.put(DiffusionMode.class, currentDiff);

        if (selectedFile != null) nextParams.put(File.class, selectedFile);
        if (needOutput && outputDir != null) nextParams.put(Path.class, outputDir.toPath());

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
        System.out.println("  перестановка = " + currentPerm);
        System.out.println("  диффузия     = " + currentDiff);
        if (selectedFile != null) {
            System.out.println("  вход         = " + selectedFile.getAbsolutePath());
        } else {
            System.out.println("  вход         = — (данные будут получены по сети)");
        }
        if (needOutput && outputDir != null) {
            System.out.println("  результат    = " + outputDir.getAbsolutePath());
        }
        if (mode == CipherMode.NETWORK_SEND) {
            System.out.println("  IP получателя = " + nextParams.get(String.class));
        }
    }

    // ==========================================================
    //  РАЗРЕШЕНИЕ КОНФЛИКТОВ
    // ==========================================================

    private record ConflictChoice(boolean replace, boolean applyToAll) {
    }

    private Set<File> resolveConflicts(CipherMode mode) {
        if (outputDir == null || selectedFile == null) {
            AppLogger.warning("resolveConflicts вызван без outputDir/selectedFile — пропускаем.");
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
            AppLogger.info("Конфликтов имён не обнаружено.");
            return toSkip;
        }

        AppLogger.warning(String.format("Обнаружено конфликтов: %d из %d", conflictSources.size(), sources.size()));

        Boolean applyToAllReplace = null;
        for (int i = 0; i < conflictSources.size(); i++) {
            File src = conflictSources.get(i);
            File target = srcToTarget.get(src);
            if (applyToAllReplace != null) {
                if (!applyToAllReplace) toSkip.add(src);
                continue;
            }
            ConflictChoice choice = showReplaceDialog(src, target, i + 1, conflictSources.size());
            if (choice == null) return null;
            if (!choice.replace()) toSkip.add(src);
            if (choice.applyToAll()) applyToAllReplace = choice.replace();
        }
        return toSkip;
    }

    private String computeTargetName(CipherMode mode, File src) {
        boolean decryptMode = (mode == CipherMode.DECRYPT || mode == CipherMode.BENDECRYPT);
        return decryptMode
                ? CipherUtils.baseName(src.getName()).replace(CipherUtils.ENCRYPTED_SUFFIX, "") + "_decrypted.png"
                : CipherUtils.safeStem(src.getName()) + CipherUtils.ENCRYPTED_SUFFIX + ".png";
    }

    private ConflictChoice showReplaceDialog(File source, File target, int index, int total) {
        Dialog<ConflictChoice> dialog = new Dialog<>();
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

        Label existInfo = new Label("  " + formatSize(target.length()) + "   "
                + formatDate(target.lastModified()) + "\n  " + target.getAbsolutePath());
        existInfo.setStyle("-fx-font-size: 12px; -fx-text-fill: #555;");

        Label newInfo = new Label("  " + formatSize(source.length()) + "   "
                + formatDate(source.lastModified()) + "\n  " + source.getAbsolutePath());
        newInfo.setStyle("-fx-font-size: 12px; -fx-text-fill: #555;");

        CheckBox applyToAll = new CheckBox();
        if (total <= 1) {
            applyToAll.setVisible(false);
            applyToAll.setManaged(false);
        } else applyToAll.setText("Применить ко всем оставшимся (" + (total - index) + " из " + total + ")");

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

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " Б";
        if (bytes < 1024 * 1024) return String.format("%.1f КБ", bytes / 1024.0);
        return String.format("%.1f МБ", bytes / (1024.0 * 1024.0));
    }

    private static String formatDate(long millis) {
        return new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm")
                .format(new java.util.Date(millis));
    }

    private void showAlert(String msg) {
        new Alert(Alert.AlertType.INFORMATION, msg).showAndWait();
    }

    private Stage getStage() {
        return (Stage) root.getScene().getWindow();
    }

    // ==========================================================
    //  УПРАВЛЕНИЕ ДОСТУПНОСТЬЮ
    // ==========================================================

    private void updateEnabledState() {
        CipherMode mode = getSelectedMode();
        boolean needOutput = (mode != CipherMode.BENCHMARK && mode != CipherMode.NETWORK_SEND);
        boolean needInput = (mode != CipherMode.NETWORK_RECEIVE);
        boolean needMethods = (mode == CipherMode.ENCRYPT || mode == CipherMode.BENCRYPT || mode == CipherMode.NETWORK_SEND);

        // Блокируем/разблокируем кнопки пресетов
        for (javafx.scene.control.Toggle t : presetGroup.getToggles()) {
            if (t instanceof ToggleButton btn) {
                btn.setDisable(!modeChosen || !needMethods);
                // Визуально приглушаем неактивные кнопки
                btn.setOpacity((!modeChosen || !needMethods) ? 0.4 : 1.0);
            }
        }

        if (dropZoneBox != null) {
            dropZoneBox.setDisable(!modeChosen || !needInput);
        }
        if (chooseButton != null) {
            chooseButton.setDisable(!modeChosen || !needInput);
        }

        if (outputZoneBox != null) {
            outputZoneBox.setVisible(needOutput);
            outputZoneBox.setManaged(needOutput);
            outputZoneBox.setDisable(!needOutput || !modeChosen);
        }
        if (chooseOutputButton != null) {
            chooseOutputButton.setDisable(!needOutput || !modeChosen);
        }
        if (outputLabel != null) {
            outputLabel.setVisible(needOutput);
            outputLabel.setManaged(needOutput);
        }

        if (dropHint != null) {
            if (!modeChosen) {
                dropHint.setText("Сначала выберите режим");
            } else if (mode == CipherMode.NETWORK_RECEIVE) {
                dropHint.setText("Входной файл не требуется — данные придут по сети");
            } else if (mode == CipherMode.BENCHMARK) {
                dropHint.setText("Перетащите файл ИЛИ папку сюда\nФорматы: " + String.join(", ", image_extensions));
            } else if (isFolderMode()) {
                dropHint.setText("Перетащите папку с изображениями\nФорматы: " + String.join(", ", image_extensions));
            } else {
                dropHint.setText("Перетащите файл сюда\nФорматы: " + String.join(", ", image_extensions));
            }
        }

        if (outputHint != null && needOutput) {
            if (!modeChosen) outputHint.setText("Сначала выберите режим");
            else if (mode == CipherMode.NETWORK_RECEIVE)
                outputHint.setText("Выберите папку для сохранения принятого файла");
            else if (!inputChosen && needInput) outputHint.setText("Сначала выберите входной файл/папку");
            else outputHint.setText("Перетащите папку для результата сюда");
        }

        if (runButton != null) {
            boolean methodsChosen = true;
            if (needMethods) {
                methodsChosen = (currentPerm != null && currentDiff != null);
            }
            boolean outputIsReady = needOutput ? outputChosen : true;
            boolean inputIsReady = needInput ? (inputChosen && selectedFile != null) : true;
            runButton.setDisable(!(modeChosen && inputIsReady && outputIsReady && methodsChosen));
        }
    }
}