package api;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Token de sesión firmado con HMAC-SHA256: idUsuario.expiración.firma */
final class Token {

    private static final long DURACION_SEGUNDOS = 8 * 60 * 60;
    private final byte[] secreto;

    Token(String secretoConfigurado) {
        if (secretoConfigurado == null || secretoConfigurado.isBlank()) {
            secreto = new byte[32];
            new SecureRandom().nextBytes(secreto);
            System.out.println("AVISO: sin TOKEN_SECRET; las sesiones "
                    + "se cerrarán al reiniciar el servidor.");
        } else if (secretoConfigurado.length() < 32) {
            throw new IllegalStateException(
                    "TOKEN_SECRET debe tener al menos 32 caracteres.");
        } else {
            secreto = secretoConfigurado.getBytes(StandardCharsets.UTF_8);
        }
    }

    String crear(long idUsuario) {
        String datos = idUsuario + "."
                + (Instant.now().getEpochSecond() + DURACION_SEGUNDOS);
        return datos + "." + firmar(datos);
    }

    /** Devuelve el id del usuario, o null si el token es inválido o venció. */
    Long validar(String token) {
        String[] partes = token.split("\\.");
        if (partes.length != 3) {
            return null;
        }
        byte[] esperada = firmar(partes[0] + "." + partes[1])
                .getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(esperada,
                partes[2].getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        if (Long.parseLong(partes[1]) < Instant.now().getEpochSecond()) {
            return null;
        }
        return Long.parseLong(partes[0]);
    }

    private String firmar(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
