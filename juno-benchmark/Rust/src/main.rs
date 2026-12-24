//! Rust (esp-hal, no_std) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and
//! output format, on bare metal without ESP-IDF. Volatile writes keep LLVM from removing the loops, exactly as the
//! volatile fields do in the Java version. The LED is the board's, as in Juno: the Nano ESP32's built-in LED (D13,
//! GPIO48) or the ESP32-CAM's red LED (GPIO33).
#![no_std]
#![no_main]

use core::ptr::{read_volatile, write_volatile};

use esp_backtrace as _;
use esp_hal::delay::Delay;
use esp_hal::gpio::{Level, Output, OutputConfig};
use esp_hal::main;
use esp_hal::time::Instant;
use esp_println::println;

esp_bootloader_esp_idf::esp_app_desc!();

const ITERATIONS: i32 = 10_000_000;
const TOGGLE_PASSES: i32 = 250_000;
const TOGGLES_PER_PASS: i32 = 4;
const TOGGLE_CYCLES: i32 = TOGGLE_PASSES * TOGGLES_PER_PASS;

static mut SINK: i32 = 0;
static mut COUNTER: i32 = 0;

#[main]
fn main() -> ! {
    let peripherals = esp_hal::init(esp_hal::Config::default());
    #[cfg(feature = "esp32s3")]
    let pin = peripherals.GPIO48;
    #[cfg(feature = "esp32")]
    let pin = peripherals.GPIO33;
    let mut led = Output::new(pin, Level::Low, OutputConfig::default());
    let delay = Delay::new();
    let mut round: u32 = 0;
    loop {
        delay.delay_millis(5_000);
        round += 1;
        println!("Rust loop and GPIO benchmark round {}", round);

        let start = Instant::now();
        for_loop();
        println!("for-loop {} {}ms", ITERATIONS, start.elapsed().as_millis());

        let start = Instant::now();
        while_loop();
        println!("while-loop {} {}ms", ITERATIONS, start.elapsed().as_millis());

        let start = Instant::now();
        toggle(&mut led);
        let elapsed = start.elapsed().as_micros();
        println!("gpio-toggle {} {}us", TOGGLE_CYCLES, elapsed);
        println!("gpio-frequency {}Hz", TOGGLE_CYCLES as u64 * 1_000_000 / elapsed.max(1));
    }
}

fn for_loop() {
    for i in 0..ITERATIONS {
        unsafe { write_volatile(&raw mut SINK, i) };
    }
}

fn while_loop() {
    unsafe {
        write_volatile(&raw mut COUNTER, 0);
        while read_volatile(&raw const COUNTER) < ITERATIONS {
            write_volatile(&raw mut COUNTER, read_volatile(&raw const COUNTER) + 1);
        }
    }
}

fn toggle(led: &mut Output) {
    for _ in 0..TOGGLE_PASSES {
        led.set_high();
        led.set_low();
        led.set_high();
        led.set_low();
        led.set_high();
        led.set_low();
        led.set_high();
        led.set_low();
    }
}
