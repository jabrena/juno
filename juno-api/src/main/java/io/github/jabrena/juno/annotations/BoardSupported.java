package io.github.jabrena.juno.annotations;

/**
 * A type token for an Arduino board {@link Board @Board} can select as a compilation target.
 *
 * @since 0.1.0
 */
public sealed interface BoardSupported permits
        ArduinoUnoR3Board,
        ArduinoUnoR4WiFiBoard,
        ArduinoNanoEsp32Board,
        AiThinkerEsp32CamBoard,
        M5StackCardputerBoard,
        M5StackChainCaptainBoard,
        RaspberryPico2WifiBoard,
        ArduinoPortentaH7Board,
        LilygoTDisplayS3Board,
        ArduinoUnoQBoard,
        M5StackCoreP4xBoard {
}
