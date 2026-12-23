package io.github.jabrena.juno.hardware.net;

/**
 * Wi-Fi connection control. {@link io.github.jabrena.juno.hardware.MCU#getWifi()} is the board's own radio, which the
 * compiler lowers to the Arduino board networking stack ({@code WiFiS3} on UNO R4 WiFi). The UNO R3 has no radio and no network support. A unit test passes
 * {@code mock(Wifi.class)}. Get it once, at startup, and pass it to the classes that need it.
 *
 * <p>{@code ssid}/{@code password} may be string literals or stable runtime strings returned by a
 * {@code SecretStore} or another board-side configuration source. This keeps credentials out of firmware.
 */
public interface Wifi {

    /** Default name for Juno's open, local-development access point. */
    String DEFAULT_ACCESS_POINT_SSID = "JunoAP";

    /** An empty passphrase deliberately makes {@link #DEFAULT_ACCESS_POINT_SSID} an open network. */
    String DEFAULT_ACCESS_POINT_PASSWORD = "";

    /** The {@link #status} value once connected, mirroring Arduino's {@code WL_CONNECTED}. */
    int STATUS_CONNECTED = 3;

    /**
     * The {@link #status} value when the board gets no answer from its Wi-Fi hardware, mirroring Arduino's
     * {@code WL_NO_SHIELD}.
     */
    int STATUS_NO_SHIELD = 255;

    /** The {@link #status} value once {@link #beginAP} is serving, mirroring {@code WL_AP_LISTENING}. */
    int STATUS_AP_LISTENING = 7;

    /**
     * The {@link #status} value while not connected because {@link #begin} did not hear its network, mirroring
     * Arduino's {@code WL_NO_SSID_AVAIL}. Every Juno board's radio works on 2.4 GHz only, so a network that exists
     * only on 5 GHz is never heard: the usual causes are a 5 GHz-only network (a router often names that band with a
     * {@code _5G} suffix and the 2.4 GHz one without it), a board out of range, or a misspelled name.
     */
    int STATUS_SSID_NOT_FOUND = 1;

    /** The {@link #scannedBand} value of a network on a 2.4 GHz channel (1 to 14). */
    int BAND_2_4_GHZ = 2400;

    /** The {@link #scannedBand} value of a network on a 5 GHz channel (32 and above). */
    int BAND_5_GHZ = 5000;

    /** The {@link #scannedSecurity} value of an open network, joined with an empty password. */
    int SECURITY_OPEN = 0;

    /** The {@link #scannedSecurity} value of a network joined with a password (WEP, WPA, WPA2 or WPA3 Personal). */
    int SECURITY_PERSONAL = 1;

    /**
     * The {@link #scannedSecurity} value of an enterprise (802.1X) network, which needs a user and a certificate, so
     * {@link #begin} cannot join it. Only the ESP32 boards' library tells these apart; the others report them as
     * {@link #SECURITY_PERSONAL} or {@link #SECURITY_UNKNOWN}.
     */
    int SECURITY_ENTERPRISE = 2;

    /** The {@link #scannedSecurity} value when the radio did not report the network's security. */
    int SECURITY_UNKNOWN = 3;

    /**
     * Starts station-mode Wi-Fi on boards with an onboard radio. It first scans, which takes a few seconds and replaces
     * the {@link #scanNetworks} results: while {@code ssid} is not among the networks heard and the board is not
     * connected, {@link #status} reports {@link #STATUS_SSID_NOT_FOUND}. It joins anyway, so a hidden network still
     * connects.
     */
    void begin(String ssid, String password);

    /**
     * Starts the board as a Wi-Fi access point named {@code ssid}, so a phone or laptop can join it
     * directly (typically to serve a provisioning page, as {@link
     * io.github.jabrena.juno.hardware.net.WifiProvisioner} does). On UNO R4 WiFi and ESP32 boards, {@code password} is a WPA2
     * passphrase of at least 8 characters, or empty for an open network; call {@link #localIP} after
     * {@link #status} reports {@link #STATUS_AP_LISTENING} to obtain the access point's address.
     */
    void beginAP(String ssid, String password);

    /**
     * Stops the access point started by {@link #beginAP}, typically once provisioning has joined a network. On ESP32
     * boards and the Raspberry Pi Pico 2 W the access point can run alongside the station, so a network joined with
     * {@link #begin} meanwhile stays connected. On UNO R4 WiFi and Portenta H7 the radio serves one mode at a time and
     * {@link #begin} already ended the access point; there this only stops an access point that is still listening.
     */
    void endAP();

    int status();

    /**
     * Writes the board's current IPv4 address into {@code octets} (caller-owned, at least 4
     * entries), one byte value (0-255) per element, most significant first — e.g. {@code 192, 168,
     * 1, 45}. When {@link #status} reports {@link #STATUS_AP_LISTENING}, this is the access point's
     * address; when it reports {@link #STATUS_CONNECTED}, it is the station address. Juno has no
     * heap, so there is no {@code String}-returning form here — print each octet with {@link
     * io.github.jabrena.juno.hardware.serial.Serial#print(int)} and a literal {@code "."} between them.
     */
    void localIP(int[] octets);

    /**
     * Writes the IPv4 address of the router the board is connected to (its gateway) into {@code octets} (at least 4
     * entries), in the same form as {@link #localIP}. Only meaningful once {@link #status} reports {@link
     * #STATUS_CONNECTED}; a gateway that does not share the board's subnet usually means a bad DHCP lease.
     */
    void gatewayIP(int[] octets);

    /**
     * Writes the Wi-Fi interface's six-byte hardware (MAC) address into {@code octets} (at least 6 entries), one byte
     * value (0-255) per element, most significant first; print them in hex to compare against a router's client
     * list.
     */
    void macAddress(int[] octets);

    /**
     * Scans for the networks the radio can hear, which takes a few seconds; the {@code scanned*} methods then read
     * them, by index from 0, until the next scan or {@link #begin}. A 2.4 GHz radio never hears a 5 GHz network.
     *
     * @return how many networks were found, or a negative value when the scan failed
     */
    int scanNetworks();

    /**
     * Copies the name of the scanned network {@code index} into {@code name}, as UTF-8 bytes, truncated to its length.
     *
     * @param index the network, from 0
     * @param name a caller-owned buffer; 32 bytes hold any SSID
     * @return how many bytes were copied, or 0 when {@code index} is not a scanned network
     */
    int scannedSsid(int index, byte[] name);

    /**
     * The signal strength of the scanned network {@code index}.
     *
     * @param index the network, from 0
     * @return the RSSI in dBm (closer to 0 is stronger), or 0 when {@code index} is not a scanned network
     */
    int scannedRssi(int index);

    /**
     * The channel of the scanned network {@code index}.
     *
     * @param index the network, from 0
     * @return the channel number, or 0 when {@code index} is not a scanned network
     */
    int scannedChannel(int index);

    /**
     * The band of the scanned network {@code index}, from its channel.
     *
     * @param index the network, from 0
     * @return {@link #BAND_2_4_GHZ}, {@link #BAND_5_GHZ}, or 0 when {@code index} is not a scanned network
     */
    int scannedBand(int index);

    /**
     * The security of the scanned network {@code index}.
     *
     * @param index the network, from 0
     * @return {@link #SECURITY_OPEN}, {@link #SECURITY_PERSONAL}, {@link #SECURITY_ENTERPRISE} or
     *     {@link #SECURITY_UNKNOWN}, which is also the answer when {@code index} is not a scanned network
     */
    int scannedSecurity(int index);

    /**
     * Whether {@link #begin} can join the scanned network {@code index}: it is on 2.4 GHz and is not an enterprise
     * network. A right password is still needed.
     *
     * @param index the network, from 0
     * @return true when the board can join it, false otherwise or when {@code index} is not a scanned network
     */
    boolean scannedJoinable(int index);
}
