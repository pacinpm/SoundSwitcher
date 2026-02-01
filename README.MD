# SoundSwitcher

**SoundSwitcher** is a lightweight, Java-based system tray application for Linux. It allows users to quickly switch between available audio output devices (sinks) with a single click or menu selection. It acts as a GUI wrapper for `pactl` commands, compatible with PulseAudio and PipeWire.

## Features

* **System Tray Integration**: Minimalistic icon residing in your system tray.
* **Smart Cycling**: Implements logic similar to a **`--next`** flag, rotating through available audio sinks sequentially.
* **Auto-Discovery**: Automatically detects connected devices (Headphones, Speakers, HDMI, etc.).
* **Stream Moving**: Automatically moves currently playing audio streams to the newly selected device.

## Requirements

* **Java 21** (or higher) installed.
* **Maven** (for building the project).
* **pactl** utility (usually part of `pulseaudio-utils`).

## Building the Project

This project uses Maven and the Shade plugin to create a portable Fat-JAR.

1. Open your terminal in the project directory.
2. Run the build command:

   ```bash
   mvn clean package
   ```

3. The executable file will be generated at: `target/SoundSwitcher.jar`

## Installation & Usage

### Option 1: Quick Run

You can run the application directly from the terminal:

```bash
java -jar target/SoundSwitcher.jar
```

### Option 2: System Menu Integration (.desktop)

To add SoundSwitcher to your application menu and enable pinning to the dock/dash:

1. Create a desktop entry file:

   ```bash
   nano ~/.local/share/applications/soundswitcher.desktop
   ```

2. Paste the following configuration (**Update the `Exec` path to match your project location!**):

   ```ini
   [Desktop Entry]
   Type=Application
   Name=SoundSwitcher
   Comment=Switch audio outputs quickly
   # REPLACE /path/to/ WITH YOUR ACTUAL PATH TO THE JAR FILE
   Exec=java -jar /home/YOUR_USERNAME/IdeaProjects/SoundSwitcher/target/SoundSwitcher.jar
   Icon=audio-card
   Terminal=false
   Categories=AudioVideo;Audio;Utility;
   ```

3. Make the file executable:

   ```bash
   chmod +x ~/.local/share/applications/soundswitcher.desktop
   ```

4. You can now find **SoundSwitcher** in your system application menu.

### Option 3: Autostart

To start the application automatically on login:

```bash
cp ~/.local/share/applications/soundswitcher.desktop ~/.config/autostart/
```

## How it works (The `--next` logic)

The core functionality operates on a "next sink" principle. When triggered, the application:
1. Lists all available sinks using `pactl list short sinks`.
2. Identifies the current default sink.
3. Calculates the **next** index in the list (looping back to the start if necessary).
4. Executes `pactl set-default-sink` for the new target.

## Installation (Ubuntu/Debian)

1. Download the latest `.deb` package from the [Releases](https://github.com/pacinpm/SoundSwitcher/releases) page.
2. Install it using the following command:
   ```bash
   sudo apt install ./soundswitcher_1.2_all.deb
   

## License

This project is licensed under the GNU General Public License v3.0 - see the [LICENSE](LICENSE) file for details.