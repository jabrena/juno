package io.github.jabrena.juno.remote.mouldking;

import io.github.jabrena.juno.hardware.net.BluetoothLe;

/**
 * Remote control of Mould King 4.0 Powered Modules (MK4.0, M0006) through the board's {@link BluetoothLe}
 * advertisement, as the Mould King and BrickController2 apps do. The module is a receiver only: it listens for the
 * board's broadcasts and never answers, so it appears in no scan, needs no connection, and reports nothing back.
 *
 * <p>A module answers on {@link MKChannel#CHANNEL_1} after power-on; its button moves it on to channels 2 and 3, so up
 * to three modules share one board. {@link #connect} broadcasts the connect telegram: each module that hears it
 * switches to Bluetooth control and, until it is switched off, obeys only the {@code appId} it first heard. Then
 * {@link #setSpeed} sets one {@link MKPort} of one channel and broadcasts the ports of all three channels; the board
 * keeps repeating that broadcast, so a module stays as it was told until the next change. {@link MKMotor} drives one
 * port as a {@link io.github.jabrena.juno.robotics.DCMotor}.
 *
 * <p>Create one at startup: its buffers are allocated once, so the calls allocate nothing.
 *
 * @since 0.3.0
 */
public final class RemoteMouldKing40 {
    /** The highest speed step, forward; {@code -MAX_SPEED} is full speed backward and 0 stops the output. */
    public static final int MAX_SPEED = 7;

    /** Mould King's company identifier in the manufacturer data, little-endian on air. */
    private static final int COMPANY_ID = 0xFFF0;
    private static final int CHANNELS = 3;
    private static final int PORTS = 4;
    private static final int STOP = 0x8;
    private static final int PORT_BYTES_START = 3;

    private final BluetoothLe radio;
    private final MouldKingFrame frame = new MouldKingFrame();
    private final byte[] connectTelegram = {(byte) 0xAD, 0, 0, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x4F, 0x52};
    private final byte[] commandTelegram = {0x7D, 0, 0, (byte) 0x88, (byte) 0x88, (byte) 0x88, (byte) 0x88,
        (byte) 0x88, (byte) 0x88, (byte) 0x82};
    private final int[] speeds = new int[CHANNELS * PORTS];
    private final byte[] advertisement = new byte[2 + MouldKingFrame.PAYLOAD_BYTES];

    /**
     * Drives modules through {@code radio}, identified to them as {@code appId}: keep it fixed, so a module that
     * already obeys this board still does after the board restarts.
     */
    public RemoteMouldKing40(BluetoothLe radio, int appId) {
        this.radio = radio;
        connectTelegram[1] = (byte) (appId >> 8);
        connectTelegram[2] = (byte) appId;
        commandTelegram[1] = (byte) (appId >> 8);
        commandTelegram[2] = (byte) appId;
        advertisement[0] = (byte) COMPANY_ID;
        advertisement[1] = (byte) (COMPANY_ID >> 8);
    }

    /**
     * Broadcasts the connect telegram, which a module just switched on needs before it obeys any command; keep it on
     * air for a second or two before the first {@link #setSpeed}.
     *
     * @return whether the board is advertising it
     */
    public boolean connect() {
        return advertise(connectTelegram, connectTelegram.length);
    }

    /**
     * Sets {@code port} of the module on {@code channel} to {@code speed}, clamped to {@code -MAX_SPEED..MAX_SPEED}:
     * negative is backward, positive forward, 0 stops it; for a Power Functions servo it is the steering angle. Then
     * broadcasts the ports of all three channels.
     *
     * @return whether the board is advertising it
     */
    public boolean setSpeed(MKChannel channel, MKPort port, int speed) {
        speeds[index(channel, port)] = speed > MAX_SPEED ? MAX_SPEED : speed < -MAX_SPEED ? -MAX_SPEED : speed;
        return send();
    }

    /** The speed step last set on {@code port} of the module on {@code channel}. */
    public int getSpeed(MKChannel channel, MKPort port) {
        return speeds[index(channel, port)];
    }

    /** Stops every port of the module on {@code channel}, and broadcasts it. */
    public boolean stop(MKChannel channel) {
        for (int port = 0; port < PORTS; port++) {
            speeds[channel.value() * PORTS + port] = 0;
        }
        return send();
    }

    /** Stops every port of every module, and broadcasts it. */
    public boolean stopAll() {
        for (int i = 0; i < speeds.length; i++) {
            speeds[i] = 0;
        }
        return send();
    }

    /** Stops every port of every module, broadcasts that, then stops advertising. */
    public void disconnect() {
        stopAll();
        radio.stopAdvertising();
    }

    private boolean send() {
        for (int channel = 0; channel < CHANNELS; channel++) {
            for (int port = 0; port < PORTS; port++) {
                int position = PORT_BYTES_START + channel * 2 + port / 2;
                int nibble = nibble(speeds[channel * PORTS + port]);
                int current = commandTelegram[position] & 0xFF;
                commandTelegram[position] = (byte) (port % 2 == 1 ? current & 0xF0 | nibble
                        : current & 0x0F | nibble << 4);
            }
        }
        return advertise(commandTelegram, commandTelegram.length);
    }

    /**
     * A speed step as the module's nibble: 8 stops, 9 to 15 run forward faster towards 15, and 1 to 7 run backward
     * faster towards 7, so full speed backward is 7. On a Mould King 4.0 module, nibble 1 only hums a loaded motor.
     */
    private static int nibble(int speed) {
        return speed > 0 ? STOP + speed : speed < 0 ? -speed : STOP;
    }

    private static int index(MKChannel channel, MKPort port) {
        return channel.value() * PORTS + port.value();
    }

    private boolean advertise(byte[] telegram, int length) {
        frame.encode(telegram, length, advertisement, 2);
        return radio.advertise(advertisement, advertisement.length);
    }
}
