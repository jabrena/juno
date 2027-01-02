package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.board.Capability;

/**
 * The board a program is linked for, and whether the program uses the board's radio add-on.
 *
 * @since 0.3.0
 */
record LinkTarget(Board board, boolean addOnUsed) {

    boolean supports(Capability capability) {
        return addOnUsed ? board.supportsWithAddOn(capability) : board.supports(capability);
    }

    /** How to get a missing {@code capability} from the add-on, to end a diagnostic with; empty when it has none. */
    String addOnHint(Capability capability) {
        boolean fromAddOn = !board.supports(capability) && board.supportsWithAddOn(capability);
        boolean onboardRadio = capability == Capability.ONBOARD_WIFI && board.supports(Capability.STAMP_ADD_ON_C6);
        String accessor = switch (capability) {
            case BLUETOOTH_SCAN -> "getBluetoothLe()";
            case BLUETOOTH_HID_HOST -> "getBluetoothHidHost()";
            default -> "getWifi()";
        };
        return fromAddOn || onboardRadio
                ? "; with a Stamp-AddOn C6 fitted, take the radio from new StampAddOnC6()." + accessor : "";
    }
}
