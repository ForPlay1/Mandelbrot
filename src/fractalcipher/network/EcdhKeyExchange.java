package fractalcipher.network;

import java.security.PublicKey;

/**
 * Заглушка (Stub) для протокола обмена ключами ECDH.
 * <p>
 * В будущих версиях здесь будет реализована генерация ключей на кривой P-256
 * и вычисление общего секрета (Shared Secret) для сессионного шифрования.
 * </p>
 */
public class EcdhKeyExchange {
    public EcdhKeyExchange() {
        // TODO: Инициализация KeyPairGenerator и KeyAgreement
    }

    public PublicKey getPublicKey() {
        throw new UnsupportedOperationException("Сетевой модуль еще не реализован");
    }

    public byte[] generateSharedSecret(PublicKey otherPublicKey) {
        throw new UnsupportedOperationException("Сетевой модуль еще не реализован");
    }
}