## MediaSync

Navidrome(Subsonic API)의 재생목록 하나를 선택해, 그 재생목록의 음악을 기기의 `Music` 폴더와 동기화하는 Android 앱입니다.
재생목록에 없는 로컬 음악 파일은 삭제하고, 없는 곡은 다운로드합니다.

### 사용법
1. Navidrome 서버를 준비합니다. (사용자 계정 필요)
2. [Releases](../../releases)에서 최신 APK를 받아 기기에 설치합니다. (직접 빌드해도 됩니다)
3. 앱에서 Navidrome 주소, 사용자명, 비밀번호를 입력하고 **재생목록 불러오기**를 누릅니다.
4. 동기화할 재생목록을 하나 선택하고 **동기화**를 누릅니다.

> ⚠️ 재생목록에 없는 `Music` 폴더 안의 음악 파일은 **삭제**됩니다. 다른 음악이 들어 있는 기기라면 주의하세요.
> 재생목록이 비어 있으면 동기화를 중단합니다.

### 참고
- 서버 주소는 `https://`를 권장합니다. `http://`는 Android 기본 설정에서 차단됩니다.
- 서버가 반환하는 곡의 `path`(라이브러리 기준 상대경로)와 기기의 `Music/` 아래 상대경로를 비교합니다.

### 빌드 / 릴리스
- `main`에 push하면 GitHub Actions가 서명된 release APK를 빌드해 Releases에 업로드합니다.
- 저장소 Secrets에 `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`가 필요합니다.

---

### Usage
Syncs one selected playlist from Navidrome (Subsonic API) with the device's `Music` folder.
Local audio files not in the playlist are deleted; missing tracks are downloaded.

1. Prepare a Navidrome server (with a user account).
2. Download the latest APK from [Releases](../../releases) and install it on your device (or build it yourself).
3. Enter the Navidrome URL, username and password in the app, then tap **Load playlists**.
4. Select a playlist and tap **Sync**.

> ⚠️ Audio files in the `Music` folder that are not in the playlist will be **deleted**.
> Sync is aborted if the playlist is empty.

### Notes
- `https://` is recommended; plain `http://` is blocked by default on Android.
- Tracks are matched by the server-reported `path` (relative to the library) against the relative path under the device's `Music/` folder.

### Build / Release
- Pushing to `main` triggers GitHub Actions to build a signed release APK and upload it to Releases.
- Requires repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
