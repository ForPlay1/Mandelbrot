package fractalcipher.network;

import java.security.*;
import java.security.spec.ECGenParameterSpec;
import javax.crypto.KeyAgreement;

/**
 * Реализация протокола ключевого соглашения ECDH (Elliptic Curve Diffie-Hellman).
 * <p>
 * Основано на теоретической части статьи коллег. Используется стандартная кривая
 * P-256 (secp256r1), рекомендованная как наиболее эффективная.
 * </p>
 * <p>
 * <b>Обеспечение прямой секретности (Forward Secrecy):</b> экземпляр этого
 * класса создается заново для каждой новой сессии обмена файлами.
 * </p>
 */
public class EcdhKeyExchange {

    private final KeyPair keyPair;
    private final KeyAgreement keyAgreement;

    /**
     * Инициализирует генератор ключей и объект для согласования.
     * @throws RuntimeException если криптографический провайдер не поддерживает ECDH или P-256.
     */
    public EcdhKeyExchange() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(new ECGenParameterSpec("secp256r1"));
            this.keyPair = kpg.generateKeyPair();

            this.keyAgreement = KeyAgreement.getInstance("ECDH");
            this.keyAgreement.init(keyPair.getPrivate());
        } catch (Exception e) {
            throw new RuntimeException("Ошибка инициализации ECDH: " + e.getMessage(), e);
        }
    }

    /**
     * Возвращает публичный ключ текущего участника, который должен быть
     * передан по открытому каналу собеседнику.
     *
     * @return публичный ключ P-256
     */
    public PublicKey getPublicKey() {
        return keyPair.getPublic();
    }

    /**
     * Вычисляет общий секрет (Shared Secret) на основе публичного ключа собеседника.
     * <p>
     * В статье предлагается использовать общий секрет как сид для SHA1PRNG.
     * Однако наш проект использует модуль {@link fractalcipher.model.KeyDerivation},
     * который ожидает на входе 32 байта (256 бит) для генерации детерминированных параметров.
     * Поэтому мы пропускаем результат ECDH через SHA-256, чтобы получить ровно
     * 32 байта мастер-ключа.
     * </p>
     *
     * @param otherPublicKey публичный ключ собеседника
     * @return 32-байтный мастер-ключ (SHA-256 от общего секрета ECDH)
     * @throws RuntimeException если не удалось вычислить секрет
     */
    public byte[] generateSharedSecret(PublicKey otherPublicKey) {
        try {
            keyAgreement.doPhase(otherPublicKey, true);
            byte[] rawSharedSecret = keyAgreement.generateSecret();

            // Хешируем общий секрет для получения 32-байтного мастер-ключа
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(rawSharedSecret);
        } catch (Exception e) {
            throw new RuntimeException("Ошибка вычисления общего секрета: " + e.getMessage(), e);
        }
    }
}