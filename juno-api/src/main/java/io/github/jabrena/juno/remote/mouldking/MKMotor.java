package io.github.jabrena.juno.remote.mouldking;

import io.github.jabrena.juno.robotics.DCMotor;

/**
 * One output of a Mould King 4.0 module as a {@link DCMotor}: a motor, light or Power Functions servo plugged into
 * port {@code A} to {@code D} of the module on a channel. Create it once at startup with its port, as
 * {@link io.github.jabrena.juno.remote.lego.pf.PFMotor} is bound to its port, and it changes that port only.
 *
 * <p>The power percentage is mapped onto the protocol's seven speed steps: 100 percent is speed 7, and each step is
 * about 14 percent. For a servo, {@link #setSpeed} is the steering angle, seven steps each way. The protocol has no
 * brake, so {@link #stop()} and {@link #flt()} both stop the output. {@link #isMoving()} reports the last command sent,
 * because the module sends no feedback.
 *
 * @since 0.3.0
 */
public final class MKMotor implements DCMotor {
    private static final int MAX_POWER = 100;

    private final RemoteMouldKing40 remote;
    private final MKChannel channel;
    private final MKPort port;
    private int power = MAX_POWER;
    /** {@code 1} for forward, {@code -1} for backward, {@code 0} when not driving. */
    private int direction;
    private boolean moving;

    /** A motor on {@code port} of the module on {@code channel}, driven through {@code remote}. */
    public MKMotor(RemoteMouldKing40 remote, MKChannel channel, MKPort port) {
        this.remote = remote;
        this.channel = channel;
        this.port = port;
    }

    /** Sets the power, {@code 0..100}, applied at once if the motor is moving. */
    @Override
    public void setPower(int power) {
        this.power = power > MAX_POWER ? MAX_POWER : power < 0 ? 0 : power;
        if (moving) {
            drive();
        }
    }

    @Override
    public int getPower() {
        return power;
    }

    @Override
    public void forward() {
        direction = 1;
        drive();
    }

    @Override
    public void backward() {
        direction = -1;
        drive();
    }

    @Override
    public void stop() {
        remote.setSpeed(channel, port, 0);
        direction = 0;
        moving = false;
    }

    /** Lets the output float; the protocol has no separate brake, so this is {@link #stop()}. */
    @Override
    public void flt() {
        stop();
    }

    @Override
    public boolean isMoving() {
        return moving;
    }

    /**
     * Sets the speed step directly, {@code -7..7}: negative backward, positive forward, 0 stops; for a servo, the
     * steering angle.
     */
    public void setSpeed(int speed) {
        remote.setSpeed(channel, port, speed);
        int sent = remote.getSpeed(channel, port);
        direction = sent > 0 ? 1 : sent < 0 ? -1 : 0;
        moving = direction != 0;
    }

    /** The speed step last sent, {@code -7..7}. */
    public int getSpeed() {
        return remote.getSpeed(channel, port);
    }

    private void drive() {
        remote.setSpeed(channel, port, direction * speedStep());
        moving = direction != 0;
    }

    /** Rounds the power to the nearest of the seven speed steps. */
    private int speedStep() {
        return (power * RemoteMouldKing40.MAX_SPEED + MAX_POWER / 2) / MAX_POWER;
    }
}
