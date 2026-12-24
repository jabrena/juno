// C# (.NET nanoFramework) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and
// output format. LedPin is the Nano ESP32's built-in LED (D13, GPIO48); the benchmark's runner sets each board's LED.
// With no debugger attached, nanoCLR writes Console output as plain text to the board's UART0. Where the pin cannot be
// opened, the toggle reports "unsupported".
using System;
using System.Device.Gpio;
using System.Threading;

namespace LoopAndGpioBenchmark
{
    public static class Program
    {
        private const int Iterations = 10_000_000;
        private const int TogglePasses = 250_000;
        private const int TogglesPerPass = 4;
        private const int ToggleCycles = TogglePasses * TogglesPerPass;
        private const int LedPin = 48;
        private const long TicksPerMillisecond = TimeSpan.TicksPerMillisecond;
        private const long TicksPerMicrosecond = TimeSpan.TicksPerMillisecond / 1000;

        // Every iteration touches a static field, as in the Java and C versions. nanoFramework's mscorlib has no
        // IsVolatile, so the fields cannot be volatile; Roslyn never removes a field store and the CLR interprets IL.
        private static int _sink;
        private static int _counter;

        public static void Main()
        {
            GpioPin pin = OpenLed();
            for (int round = 1; ; round++)
            {
                Thread.Sleep(5_000);
                Console.WriteLine("NanoFramework loop and GPIO benchmark round " + round);

                long start = DateTime.UtcNow.Ticks;
                ForLoop();
                Report("for-loop", Iterations, (DateTime.UtcNow.Ticks - start) / TicksPerMillisecond, "ms");

                start = DateTime.UtcNow.Ticks;
                WhileLoop();
                Report("while-loop", Iterations, (DateTime.UtcNow.Ticks - start) / TicksPerMillisecond, "ms");

                if (pin == null)
                {
                    Console.WriteLine("gpio-toggle unsupported");
                    continue;
                }
                start = DateTime.UtcNow.Ticks;
                Toggle(pin);
                long elapsed = (DateTime.UtcNow.Ticks - start) / TicksPerMicrosecond;
                Report("gpio-toggle", ToggleCycles, elapsed, "us");
                Console.WriteLine("gpio-frequency " + (ToggleCycles * 1_000_000L / (elapsed > 0 ? elapsed : 1)) + "Hz");
            }
        }

        private static GpioPin OpenLed()
        {
            try
            {
                return new GpioController().OpenPin(LedPin, PinMode.Output);
            }
            catch (Exception)
            {
                return null;
            }
        }

        private static void ForLoop()
        {
            for (int i = 0; i < Iterations; i++)
            {
                _sink = i;
            }
        }

        private static void WhileLoop()
        {
            _counter = 0;
            while (_counter < Iterations)
            {
                _counter++;
            }
        }

        private static void Toggle(GpioPin pin)
        {
            for (int pass = 0; pass < TogglePasses; pass++)
            {
                pin.Write(PinValue.High);
                pin.Write(PinValue.Low);
                pin.Write(PinValue.High);
                pin.Write(PinValue.Low);
                pin.Write(PinValue.High);
                pin.Write(PinValue.Low);
                pin.Write(PinValue.High);
                pin.Write(PinValue.Low);
            }
        }

        private static void Report(string name, int count, long time, string unit)
        {
            Console.WriteLine(name + " " + count + " " + time + unit);
        }
    }
}
