# OPUM Browser Privacy Policy

Last updated: 28 December 2026

OPUM Browser is made by OPUM-Labs ("we", "us"), Switzerland. Contact: app@opum.ch

## In short

OPUM Browser does not collect personal data. There are no accounts, no advertising, no analytics and no crash reporting. What you do in the browser stays on your device, unless you choose to sync your bookmarks with a server of your own. We do not receive your browsing history, your bookmarks, your passwords or anything else you store in the app.

## 1. Data stored on your device

The app keeps the following on your device only, so that the browser works:

- open tabs, history, bookmarks, favourites and downloads you made;
- passwords and addresses, only if you choose to save them;
- articles you save to read later, your highlights and notes, the pages you watch (with the text of their last check and the numbers they track), and what you put in start-page tiles (such as notes, to-do lists, cities and currencies);
- if you turn on the SSH client: the servers you save, your SSH keys, saved logins and saved server passwords (encrypted with a key in Android's key store), and the keys of the servers you trusted;
- cookies and site data of the websites you visit, as every browser does;
- your settings.

You can delete this data at any time in Settings (Privacy, Clear data) or by uninstalling the app. Incognito tabs keep no history, and their data is cleared as set in Settings (Incognito).

Backups are created only when you start one, or on the schedule you choose if you turn on automatic backups. A backup is encrypted with a password you choose and saved where you choose (for example your device or a cloud folder of your choice). We cannot read or recover it. For automatic backups, the password is kept on your device, locked by Android's key store, so that they can run without asking you; it is not part of the backups.

## 2. Connections the app makes

When you open a website, your device connects directly to that website and to the services the website uses. Their own privacy policies apply. OPUM Browser can block many ads and trackers on the way (Web Filter).

Apart from the websites you open, the app connects to the following services, and only for the features named:

- Your chosen search engine: for the searches you make and, if search suggestions are turned on, for the text you type in the address bar.
- Filter list providers (for example EasyList, AdGuard and the GitHub / jsDelivr servers that host lists): to download and update the lists of the Web Filter. Only the list files are requested.
- Google News, or the news feeds you add: to show news on the start page, if you turn the news on.
- Google Translate: when you translate a page or a text.
- Google Lens or Yandex Images: when you search for an image; the address of the image is sent.
- Video download helpers (snapsave.app, indown.io, twittervideodownloader.com): when you download a video or picture from a social network such as Instagram or X; the address of the post is sent so that the file can be found.
- Bookmark sync, only if you set it up: the bookmarks of a workspace are exchanged with the server you enter (your WebDAV folder, S3 bucket, Git repository or Nextcloud), with the login you enter, so that they match the floccus extension of your other browsers. With a passphrase (WebDAV and S3) the file is encrypted on your device first.
- Network check, only when you use it: the addresses, port and DNS server you enter are looked up, connected to or pinged.
- Start-page tiles, only the ones you add: Open-Meteo for the weather (the coordinates of the city you chose, and the name you type when you look for a city); Frankfurter for the exchange rates of the European Central Bank, also used for currencies in the unit converter (the currency codes); CoinGecko for coin prices (the coins and the currency you chose); Wikipedia for "On this day" (today's date). The Translate tile opens DeepL's website with the text you enter. A news feed tile loads the site or feed you choose.
- Picture of the day, only if you turn it on: the picture and its description are loaded from Wikipedia (Wikimedia) or from Bing, as you choose; Bing receives your language and region.
- Watched pages, only for the pages you watch: each page is loaded from its website on the schedule you choose, also while the app is closed. With "Stay signed in", the cookies of the workspace are sent to that website, as when you open it yourself.
- Read later: a link you save without opening it is loaded from its website in the background, so that the article can be kept.
- Downloads: if the page you download a file from links to a checksum file on its website or the file's (such as SHA256SUMS), that file is loaded to check the download.
- Search on this site, unless you turn it off: when you start typing in the address bar on a site that describes its own search in a small file, that file is loaded once from the address the site names, so that the search can be offered. Nothing is stored.
- SSH client, only if you turn it on: the app connects to the servers you add or type, and signs in with the user name and the password or key you choose. It connects to nothing else for it. Files you download or upload with its Files screen (SFTP) go only between your phone and that server, over the same encrypted connection.

Site icons for bookmarks, favourites and news are asked from the site itself. In reader mode, preview pictures of embedded YouTube videos are loaded from YouTube.

These services receive the usual technical data of any internet request, such as your IP address and the requested address. We do not receive any of it.

## 3. Permissions

The app asks for permissions only when a feature needs them:

- Location, camera and microphone: only when a website asks for them and you allow it.
- Camera: also when you take a photo for a favourite or a background image.
- Notifications: for download progress, media playback controls, the reminder while incognito tabs are open, changes on pages you watch, the timer tile, a failed automatic backup and open SSH sessions.
- Local network: to open addresses in your home network (a router, a NAS, a server of your own), and for bookmark sync with a server there. Android asks for it since Android 17.
- Install apps: to open app files (APK) you downloaded, if you choose to install them.
- Seeing apps that open links or files: to show the name and icon of the app that handles a link (for example a video or map app) and to list apps for "Open with". The app does not see the full list of installed apps.
- Biometrics: to unlock the app lock, if you turn it on. Your fingerprint or face data never leaves the system; the app only gets "unlocked" or "not unlocked".
- Storage and wallpaper: to save downloads and images and to set an image as wallpaper when you ask for it. For automatic backups, the app gets access only to the folder you pick.
- Run in the foreground: to keep SSH sessions open while you use other apps, with a notification as long as they are open.
- Start after a restart: so that checks of watched pages and automatic backups go on after your device restarts.
- Home screen shortcuts: to add a website to your home screen when you ask for it.

## 4. E-mail

If you write to us (for example with Settings, About, Feedback), we receive your e-mail address and what you write. We use it only to answer you and delete it when it is no longer needed.

## 5. Children

OPUM Browser is a general-purpose web browser. We do not knowingly collect data from anyone, including children.

## 6. Changes

If this policy changes, the new version is shipped with the app and the date above is updated.

## 7. Your rights and contact

Because we do not collect personal data, there is usually nothing we hold about you. For any question about privacy, write to app@opum.ch.

---

See also the [Terms of Service](TERMS.md). The same texts are in the app.
