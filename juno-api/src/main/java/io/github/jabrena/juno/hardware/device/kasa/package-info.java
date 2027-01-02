/**
 * Allocation-free local-network control of legacy TP-Link Kasa HS100 and HS110 smart plugs.
 *
 * <p>The plugs use TP-Link's unauthenticated legacy LAN protocol on TCP port 9999. Keep them on a
 * trusted network; newer Kasa and Tapo products do not necessarily implement this protocol.
 *
 * @since 0.1.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.device.kasa;

import org.jspecify.annotations.NullMarked;
