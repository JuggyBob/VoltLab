# Security Policy

## Reporting a Vulnerability

If you discover a security issue, APK update verification concern, or unsafe handling bug in VoltLab, please report it responsibly through GitHub rather than opening a public issue with exploit details:

1. Navigate to the **Security** tab of the [JuggyBob/VoltLab](https://github.com/JuggyBob/VoltLab) repository on GitHub.
2. Select **Report a vulnerability** to open a private GitHub Security Advisory.
3. Include steps to reproduce, affected version (`versionName` / commit), and expected impact.

## Update Package Verification

VoltLab checks `https://api.github.com/repos/JuggyBob/VoltLab/releases/latest` over HTTPS when checking for updates. Before launching Android's package installer for any downloaded `.apk`, VoltLab verifies:
- Matching application `packageName`
- Monotonic version progression (blocks downgrades)
- Signing certificate SHA-256 fingerprint match against the currently installed application

## Audio Input Privacy & Permissions

VoltLab requests `RECORD_AUDIO` only as an optional runtime permission when you explicitly open the **Live Audio** mode in the Oscilloscope or FFT Analyzer. Captured audio samples are processed solely in memory on the device for waveform and spectrum visualization — they are never recorded to disk or transmitted to any server or AI provider.

