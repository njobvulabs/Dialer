
## Privacy and permissions

Share buttons/actions were removed from File Manager, recorder, backup, OCR, Terminal, Contacts,
Call History, Text Editor, Gallery, Downloads, browser menus, Wi-Fi Transfer, and Screen
Recorder. Deliberate non-Share actions remain: SMS `ACTION_SENDTO`, File Manager **Send via
Bluetooth**, and Wi-Fi Transfer/Samba **share folder** / **Share name** wording.

Vendored ports keep their own network/service behavior: mpvEx is a local/network media player, NewPipe accesses third-party services (e.g. YouTube/SoundCloud/PeerTube/media.ccc.de) directly from the device when used, and OpenDocument Reader/OpenDocument.core render documents locally without a network dependency. Launcher Bing wallpapers fetch daily image metadata and images from `https://www.bing.com/HPImageArchive.aspx` on demand (12-hour throttle, optional Wi-Fi-only mode) and cache them under `filesDir/bing_wallpapers`; images and copyright attribution remain Microsoft/third-party property and are shown in Launcher Settings. Review each port's upstream privacy/docs and license notices before redistribution.

Backup & Restore writes one JSON file to `Download/NJ-Dialer`. Crash logs are written to
`Download/NJCrash/`. VNC passwords use Android Keystore encryption and are never passed on a
command line. yt-dlp cookie files are temporary and deleted after use. Private notes require the
PIN to view **and** to export.

The app may request phone, contacts, and call log access; SMS read/send; camera and microphone;
media/files access including All-files access; notifications and notification listener access for
the in-app Quick shade; Nearby devices for BT Mouse & Keyboard; Display over other apps for the
Floating Assistant; and device admin for optional uninstall protection and double-tap-to-lock.

## Credits

- Credits: Bible translation is Biblica® *Mawu a Mulungu mu Chichewa Chalero*, CC BY-SA 4.0;
  Nyimbo source is *Nyimbo Za Chitsitsimutso*. Emulator cores and vendored projects are listed in `THIRD_PARTY_NOTICES.md`.
