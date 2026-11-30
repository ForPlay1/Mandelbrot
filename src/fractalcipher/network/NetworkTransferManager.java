package fractalcipher.network;

import java.io.*;
import java.net.*;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;

/**
 * Менеджер сетевой передачи данных (TCP + UDP Broadcast).
 * <p>
 * Использует UDP для автоматического поиска устройств в локальной сети
 * (аналог DISCOVERY_MESSAGE из статьи) и TCP для надежной передачи файлов.
 * </p>
 */
public class NetworkTransferManager {

    /** Порт для передачи самих данных (TCP). */
    public static final int DEFAULT_PORT = 8888;

    /** Порт для широковещательного поиска устройств (UDP). */
    public static final int DISCOVERY_PORT = 8889;

    private static final String DISCOVER_MSG = "FRACTAL_CIPHER_DISCOVER";
    private static final String RESPONSE_MSG = "FRACTAL_CIPHER_HERE";

    /**
     * Сетевой пакет для передачи данных между участниками.
     * <p>
     * В статье передаются параметры генерации ключа и карта сегментов.
     * В нашем проекте передаются только <b>названия алгоритмов</b>, так как
     * параметры (seed-ы, x0) обе стороны могут независимо вычислить из общего
     * секрета (мастер-ключа) с помощью {@link fractalcipher.utils.CipherUtils}.
     * </p>
     */
    public record NetworkPacket(
            String permutationName,
            String diffusionName,
            String originalFileName,
            byte[] encryptedImageBytes
    ) implements Serializable {
        private static final long serialVersionUID = 1L;
    }

    // ==================================================================
    //  UDP DISCOVERY (ПОИСК УСТРОЙСТВ)
    // ==================================================================

    /**
     * Запускает фоновый UDP-сервер (Слушатель).
     * Получатель вызывает этот метод при выборе режима "Получить",
     * чтобы отправители могли его найти.
     */
    public static void startDiscoveryListener() {
        Thread t = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket(DISCOVERY_PORT)) {
                socket.setBroadcast(true);
                byte[] buf = new byte[256];
                while (!Thread.currentThread().isInterrupted()) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);
                    String msg = new String(packet.getData(), 0, packet.getLength());

                    if (DISCOVER_MSG.equals(msg)) {
                        // Отвечаем отправителю, что мы здесь
                        byte[] resp = RESPONSE_MSG.getBytes();
                        DatagramPacket response = new DatagramPacket(
                                resp, resp.length, packet.getAddress(), packet.getPort());
                        socket.send(response);
                    }
                }
            } catch (Exception e) {
                // Если порт занят (например, запущено два экземпляра), просто игнорируем
                System.err.println("UDP Listener error: " + e.getMessage());
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /**
     * Рассылает широковещательный запрос и собирает ответы (Отправитель).
     *
     * @param timeoutMs Время ожидания ответов (например, 2500 мс)
     * @return Список IP-адресов найденных получателей.
     */
    public static List<String> discoverReceivers(int timeoutMs) {
        List<String> ips = new ArrayList<>();
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);

            byte[] buf = DISCOVER_MSG.getBytes();

            // 1. Отправляем на глобальный broadcast (для других устройств в сети)
            try {
                DatagramPacket packet = new DatagramPacket(
                        buf, buf.length, InetAddress.getByName("255.255.255.255"), DISCOVERY_PORT);
                socket.send(packet);
            } catch (Exception e) {
                // Игнорируем ошибки широковещательной рассылки, если сеть ограничена
            }

            // 2. Отправляем на localhost (для тестирования двух окон на одном ПК)
            try {
                DatagramPacket localPacket = new DatagramPacket(
                        buf, buf.length, InetAddress.getByName("127.0.0.1"), DISCOVERY_PORT);
                socket.send(localPacket);
            } catch (Exception ignored) {}

            // Ждем ответы
            socket.setSoTimeout(timeoutMs);
            long start = System.currentTimeMillis();

            while (System.currentTimeMillis() - start < timeoutMs) {
                byte[] rbuf = new byte[256];
                DatagramPacket rpacket = new DatagramPacket(rbuf, rbuf.length);
                try {
                    socket.receive(rpacket);
                    String msg = new String(rpacket.getData(), 0, rpacket.getLength());
                    if (RESPONSE_MSG.equals(msg)) {
                        String ip = rpacket.getAddress().getHostAddress();
                        if (!ips.contains(ip)) {
                            ips.add(ip); // Добавляем уникальные IP
                        }
                    }
                } catch (SocketTimeoutException e) {
                    break; // Время вышло
                }
            }
        } catch (Exception e) {
            System.err.println("Discovery error: " + e.getMessage());
        }
        return ips;
    }

    // ==================================================================
    //  СЕССИЯ ОТПРАВИТЕЛЯ
    // ==================================================================

    /**
     * Сессия отправителя.
     * Открывает сокет, обменивается ключами, позволяет отправить пакет и закрыться.
     */
    public static class SenderSession implements AutoCloseable {
        private final Socket socket;
        private final ObjectOutputStream out;
        private final ObjectInputStream in;
        private final byte[] masterKey;

        private SenderSession(Socket socket, ObjectOutputStream out, ObjectInputStream in, byte[] masterKey) {
            this.socket = socket;
            this.out = out;
            this.in = in;
            this.masterKey = masterKey;
        }

        public byte[] getMasterKey() {
            return masterKey;
        }

        public void sendPacket(NetworkPacket packet) throws IOException {
            out.writeObject(packet);
            out.flush();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    /**
     * Устанавливает соединение с получателем и выполняет ECDH-обмен.
     *
     * @param targetIp IP-адрес получателя
     * @param port     порт получателя
     * @param ecdh     объект ECDH отправителя
     * @return сессия с вычисленным мастер-ключом для шифрования
     * @throws Exception при сетевых ошибках
     */
    public static SenderSession connectAsSender(String targetIp, int port, EcdhKeyExchange ecdh) throws Exception {
        Socket socket = new Socket(targetIp, port);
        ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
        ObjectInputStream in = new ObjectInputStream(socket.getInputStream());

        // 1. Отправляем свой публичный ключ
        out.writeObject(ecdh.getPublicKey());
        out.flush();

        // 2. Получаем ключ получателя
        PublicKey receiverKey = (PublicKey) in.readObject();

        // 3. Вычисляем общий секрет
        byte[] masterKey = ecdh.generateSharedSecret(receiverKey);

        return new SenderSession(socket, out, in, masterKey);
    }

    // ==================================================================
    //  СЕССИЯ ПОЛУЧАТЕЛЯ
    // ==================================================================

    /**
     * Сессия получателя.
     * Открывает серверный сокет, ждет отправителя, обменивается ключами,
     * позволяет прочитать пакет и закрыться.
     */
    public static class ReceiverSession implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final Socket socket;
        private final ObjectOutputStream out;
        private final ObjectInputStream in;
        private final byte[] masterKey;

        private ReceiverSession(ServerSocket serverSocket, Socket socket, ObjectOutputStream out, ObjectInputStream in, byte[] masterKey) {
            this.serverSocket = serverSocket;
            this.socket = socket;
            this.out = out;
            this.in = in;
            this.masterKey = masterKey;
        }

        public byte[] getMasterKey() {
            return masterKey;
        }

        public NetworkPacket receivePacket() throws Exception {
            return (NetworkPacket) in.readObject();
        }

        @Override
        public void close() throws IOException {
            if (socket != null && !socket.isClosed()) socket.close();
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
        }
    }

    /**
     * Открывает порт и ожидает подключения отправителя, выполняя ECDH-обмен.
     *
     * @param port порт для прослушивания
     * @param ecdh объект ECDH получателя
     * @return сессия с вычисленным мастер-ключом
     * @throws Exception при сетевых ошибках
     */
    public static ReceiverSession openAsReceiver(int port, EcdhKeyExchange ecdh) throws Exception {
        ServerSocket serverSocket = new ServerSocket(port);
        Socket socket = serverSocket.accept();
        ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
        ObjectInputStream in = new ObjectInputStream(socket.getInputStream());

        // 1. Получаем ключ отправителя
        PublicKey senderKey = (PublicKey) in.readObject();

        // 2. Отправляем свой публичный ключ
        out.writeObject(ecdh.getPublicKey());
        out.flush();

        // 3. Вычисляем общий секрет
        byte[] masterKey = ecdh.generateSharedSecret(senderKey);

        return new ReceiverSession(serverSocket, socket, out, in, masterKey);
    }
}