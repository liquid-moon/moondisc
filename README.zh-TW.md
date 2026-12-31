<p align="center"><img src="art/icon.svg" width="112" alt=""></p>
<h1 align="center">Moondisc</h1>
<p align="center">在 Android 手機與 Android TV 播放藍光、UHD 藍光、DVD 和 VCD，並顯示光碟原本的選單。</p>
<p align="center"><a href="README.md">English</a> · 繁體中文</p>

多數 Android 播放器會略過選單，直接播最長的影片。Moondisc 會執行光碟上的選單：藍光的 HDMV 和 BD-J，以及 DVD-Video 和 VCD 的選單。

> **只支援未加密的光碟。** Moondisc 沒有任何解密功能，遇到有 AACS（藍光）或 CSS（DVD）加密的光碟會拒絕開啟，市售片大多有加密。也不接受這類功能要求。

目前是測試版，[測試過哪些項目](docs/STATUS.md)另有說明（英文）。

## 功能

- 原始選單：HDMV、BD-J、DVD、VCD、彈出選單、動態選單、選單音效
- 來源：ISO 檔、內有 `BDMV` 或 `VIDEO_TS` 的資料夾（裝置內、USB 隨身碟或硬碟、網路硬碟），以及 USB 光碟機
- VCD：用 BIN 映像檔播放（要是每個磁區 2352 位元組的完整映像，不需要 CUE 檔）；左右聲道是不同語言時，可以只聽其中一邊
- 影片格式：H.264、HEVC、VC-1、MPEG-2、MPEG-1（含 DVD 去隔行）；螢幕支援 HDR 就用 HDR，不支援就轉成一般畫面
- 音訊格式：Dolby Digital、Dolby Digital Plus、TrueHD、DTS、DTS-HD、MPEG、LPCM，由 App 自己解碼，也可以直通給擴大機
- 字幕、章節。DVD 和沒有 Java 選單的光碟可以從上次的位置繼續，選單狀態也一併還原；有 Java 選單的光碟，要光碟自己會記位置才能續播
- 設定：音軌、字幕與光碟選單的語言，緩衝、HDR、3D、音訊輸出、音訊延遲
- 3D 光碟：左右並排、上下並排、紅藍眼鏡；手機可以用 HDMI 線接到 3D 電視
- 手機和電視用同一個 App，可以只用遙控器操作
- 介面語言：English、繁體中文、简体中文、日本語、한국어、Español、Français、Deutsch

## 網路硬碟使用 SMB 協定

Moondisc 透過 **SMB** 開啟網路硬碟裡的光碟，也就是 Windows「共用資料夾」使用的協定。

| | |
|---|---|
| 支援 | SMB 2 和 SMB 3：Windows 檔案分享、macOS、Linux（Samba）、NAS、路由器分享的 USB 硬碟 |
| 不支援 | FTP、NFS、WebDAV、DLNA、SMB 1 |

如果路由器或 NAS 可以選擇協定，請開啟 **SMB 2 以上**。App 只會讀取，不會更動硬碟裡的檔案。密碼用裝置金鑰庫的金鑰加密保存。設定方法見 [docs/NETWORK.md](docs/NETWORK.md)（英文）。

## USB 光碟機

接上光碟機後，在首頁選「USB 光碟機」，並允許 Android 的存取要求。不需要 root，也不用改光碟機韌體，App 只送出一般的讀取命令。

- 裝置要支援 USB 主機（OTG）。許多手機和電視的供電不夠，請用有外接電源的集線器，或本身有電源的光碟機。
- 市售光碟通常有加密，不能播。自己燒錄或原本就沒有保護的光碟可以播。

## 系統需求

| | 最低 | 建議 |
|---|---|---|
| 可以播放 | DVD、藍光 | 再加上 UHD 藍光、藍光 3D |
| 系統 | Android 7.0 | Android 14 以上 |
| CPU | 四核心，Cortex-A53 同級 | 兩顆以上大核心，Cortex-A76 2.2 GHz 同級 |
| 記憶體 | 2 GB | 4 GB |
| 影像解碼 | H.264 1080p | HEVC 4K 10-bit |
| 繪圖 | OpenGL ES 2.0 | OpenGL ES 2.0 |
| 可用空間 | 500 MB | 1 GB |
| 網路硬碟 | 60 Mbps，5 GHz Wi-Fi | 130 Mbps，Gigabit 網路線 |
| 螢幕 | 不限 | 4K HDR |
| Passthrough | 不支援 | Android 10 以上，加上支援 Dolby 或 DTS 的設備 |
| 空間音訊 | 不支援 | Android 12L 以上，手機和耳機都要支援 |

CPU 和記憶體是在電腦上模擬後推估的，不是逐台實測。實機只測過 BenQ GV50（Android 14，1080p 藍光順暢，3D 太慢）、Galaxy S24 Ultra（Android 17，4K 和 3D 都能播）、Galaxy Note10 Lite（Android 13，4K 能播），以及 2015 年的電視 Sony KD-65X8500C（Android 7，1080p 和 4K HDR 都能播，3D 太慢）。低於最低需求可能還是能裝，但不保證順暢。

## 安裝

從 Releases 頁面下載 APK 後開啟。電視可以用 *Send files to TV* 之類的 App 傳檔，或用 `adb install`。

## Kodi

`kodi/context.moondisc` 是 Android 版 Kodi 的附加元件，會在 ISO 檔的操作選單加上「用 Moondisc 開啟」。其他 App 可以用連結開啟光碟：`moondisc://open?src=<ISO 的位址，百分號編碼>`。

## 使用前要知道

- **4K 光碟需要能解 4K 的裝置。**許多 1080p 投影機和小型播放盒沒有這個能力，App 會直接說明。
- **3D 會優先用裝置的解碼器**；光碟或裝置不支援時改由 CPU 解碼，需要較快的 CPU。跑不動時會自動改用 2D。
- **音訊預設以 PCM 輸出**：立體聲，或在 HDMI 設備支援時輸出 5.1、7.1，這時 Dolby Atmos 和 DTS:X 只播放底層的 5.1 或 7.1。在設定裡改成 Passthrough，擴大機會收到光碟上的原始音軌（裝置要能送出）。杜比視界以 HDR10 播放。
- 使用 Java 選單的光碟第一次開啟要轉換選單程式，較慢的裝置可能要一兩分鐘。

## 不支援

加密光碟、HD DVD、SVCD、子母畫面、文字型字幕（TextST）、BD-Live。光碟上的程式無法連上網路。

## 編譯

用 Android Studio 開啟這個資料夾，或執行 `./gradlew assembleDebug`。解碼器已經編好放在 `app/src/main/jniLibs`，要從原始碼重編請執行 `native/build.sh`。程式架構見 [docs/CODE.md](docs/CODE.md)（英文）。

## 參與

歡迎回報問題、改進翻譯和程式，請看 [CONTRIBUTING.md](CONTRIBUTING.md)。各語言由機器翻譯，很需要母語使用者幫忙校正。

## 授權

LGPL-2.1-or-later。內含 libbluray、FFmpeg、edge264、dx、ASM 的部分程式，見 [THIRD-PARTY.md](THIRD-PARTY.md)。Kodi 附加元件採用 GPL-2.0-or-later。

Moondisc 與 Blu-ray Disc Association、Dolby、DTS、Kodi 沒有關係，也未獲其背書。這些名稱屬於各自的所有人，這裡只用來說明相容性。
