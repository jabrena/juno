// esp-hal's linker script, which places the program in the ESP32-S3's memory map.
fn main() {
    println!("cargo:rustc-link-arg=-Tlinkall.x");
}
