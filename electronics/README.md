# Electronics guide

The Tank's electronics are relatively simple. Everything is controlled by an ESP32 C3 supermini. 

The three motor drivers are connected to power, ground and have 2 input pins that are connected to the ESP32.

A visualization of the electrical schematic can be seen below. Each RZ7888 controller has two attached capacitors for smoothing voltage drops. These are not necessary but are recommended.

![Electrical schematic](electrical_schematic.png)
