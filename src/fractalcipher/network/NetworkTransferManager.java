package fractalcipher.network;

/**
 * Заглушка (Stub) для сетевого менеджера (TCP).
 * <p>
 * В будущем будет отвечать за передачу метаданных (названий алгоритмов)
 * и зашифрованных байтов изображения между сервером и клиентом.
 * </p>
 */
public class NetworkTransferManager {

    public static final int DEFAULT_PORT = 8888;

    /**
     * Сетевой пакет для передачи метаданных и изображения.
     */
    public record NetworkPacket(
            String permutationName,
            String diffusionName,
            String fileName,
            byte[] imageBytes
    ) {
        // TODO: Реализовать сериализацию при переходе с заглушки на реальную сеть
    }
}