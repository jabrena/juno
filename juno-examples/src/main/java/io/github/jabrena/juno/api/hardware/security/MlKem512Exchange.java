package io.github.jabrena.juno.api.hardware.security;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.javax.crypto.KEM;
import io.github.jabrena.juno.util.Delay;

/** Demonstrates standalone ML-KEM-512; this does not add PQC or hybrid support to HTTPS. */
@Board(ArduinoUnoR4WiFiBoard.class)
public final class MlKem512Exchange {
    private MlKem512Exchange() {
    }

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(30000);
        Serial.println("ML-KEM-512 example started");
        byte[] publicKey = new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES];
        byte[] privateKey = new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES];
        byte[] ciphertext = new byte[KEM.ML_KEM_512_CIPHERTEXT_BYTES];
        byte[] encapsulatedSecret = new byte[KEM.SHARED_SECRET_BYTES];
        byte[] decapsulatedSecret = new byte[KEM.SHARED_SECRET_BYTES];
        int keyPair = KEM.generateKeyPair(KEM.ML_KEM_512, publicKey, privateKey);
        int encapsulation = KEM.encapsulate(KEM.ML_KEM_512, ciphertext, encapsulatedSecret, publicKey);
        int decapsulation = KEM.decapsulate(KEM.ML_KEM_512, decapsulatedSecret, ciphertext, privateKey);
        Serial.print("ML-KEM-512 keypair: ");
        Serial.println(keyPair);
        Serial.print("ML-KEM-512 encapsulation: ");
        Serial.println(encapsulation);
        Serial.print("ML-KEM-512 decapsulation: ");
        Serial.println(decapsulation);
        Serial.print("ML-KEM-512 shared secret match: ");
        Serial.println(sameSecret(encapsulatedSecret, decapsulatedSecret));
    }

    private static boolean sameSecret(byte[] left, byte[] right) {
        int difference = 0;
        for (int index = 0; index < left.length; index++) {
            difference = difference | (left[index] ^ right[index]);
        }
        return difference == 0;
    }
}
