# Electronics guide

The Tank's electronics are relatively simple. Everything is controlled by an ESP32 C3 supermini. 

The three motor drivers are connected to power, ground and have 2 input pins that are connected to the ESP32.

A visualization of the electrical schematic can be seen below. Each RZ7888 controller has two attached capacitors for smoothing voltage drops. These are not necessary but are recommended.

![Electrical schematic](electrical_schematic.png)

#Components
The components that I used are as follows:
- 3x RZ7888 controllers
- 3x tantalum capacitors 47uF 10V SMD-B
- 3x ceramic capacitors 100nF 50V 1206-X7R
- 2x 7 pin female header for ESP32 supermini
- 5x JST 1.25mm connector pair (male and female) for connecting the motors, battery and power switch (normal 1.27 mm headers can also be used)
- 1x mini sliding power switch - A WEAK POINT, ON PAPER CAN ONLY CARRY 0.3 A, HOWEVER, I HAVEN'T HAD ISSUES. Use the non V2 version of the PCB design to alleviate this problem.


## Kicad Files
Provided are also KiCad files for the schematic and pcb, they can be found in ![minitank_rocni_pcb_v2.zip](minitank_rocni_pcb_v2.zip). Inside the zip, there are two versions:
- V2 version of the pcb has both the ESP32 and the motor controller power connected to the switch, so there is no draw if the switch is off.
- The non V2 version has the motor controllers connected directly to the battery, while the ESP32 is connected to the switch power, this was done so switches meant for lower amperage can be used.

The fab files used for making the PCB are also provided in ![minitank_rocni_pcb_fab.zip](minitank_rocni_pcb_fab.zip), these are for the V2 version of the pcb. Making and shipping 5 of these cost me $9.

