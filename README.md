# README：Echo Gallery

Echo Gallery 是一個旨在解決「收藏死亡」問題的個人化內容回流系統。它讓你能夠建立外部連結卡片或自建筆記，並透過自定義的回流頻率，讓有價值的內容在未來適時地回到你的瀑布流中，重新與你相遇。

目前分為「收藏回流」與「探索創作」兩個工作區，共用同一個網站與帳號。收藏回流保存值得再遇見的卡片；探索創作包含實驗場、創作台與展覽館，分別承接探索紀錄、作品編修及成果與後續價值產出。探索創作內部的來源關聯選填，不要求走完固定流程，也不以等級為個人評分。

在長期累積之外，也提供當下的滋養與選擇：透過主題看板與隨機漫遊重訪喜歡的內容，或從實驗場的研究問題與試法模板選擇想理解的問題、想嘗試的做法。只閱讀、只回饋感受都可以，不必另外產出紀錄。

探索創作以泛用「素材連結」保存參考網址、選填名稱與備註，不限來源為收藏卡片。舊收藏引用改為原卡片的完整詳情網址；點擊才開啟來源，不自動取得卡片全文或同步狀態。探索紀錄用於作品、作品收錄到展品等內部關係維持。

收藏回流提供今日回流、全部卡片、標籤管理、卡片查詢及回流狀態；探索創作提供總覽、實驗場、創作台與展覽館。總覽保留「現在行動／近期回顧」，只呈現探索創作內容。目標及議事廳已從新版程式退場；各環境的資料切換仍須分別確認。

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Java](https://img.shields.io/badge/Java-21-red)](https://openjdk.org/)
[![Vue](https://img.shields.io/badge/Vue-3.x-green)](https://vuejs.org/)

---

## ✨ 主要功能 (Features)

* **卡片與回流**：建立連結或筆記卡片，自訂回流頻率；今日回流每批最多五張，保留回流天數與稍後再看的操作。全部卡片提供更新、熱門、隨機排列、封存及稍後再看檢視。
* **主題看板與隨機漫遊**：將既有標籤以 OR／AND 組成可切換、可設預設的主題範圍；由全部卡片或主題進入單卡全文閱讀，以固定頂部導覽前後瀏覽。每輪產生新的隨機排列；候選範圍未變動時，同一輪不重複，且不影響今日回流排程。
* **實驗場與探索紀錄**：以研究領域的「起點 → 終點」聚焦方向；研究問題、探索主題及試法是可選且互不強制的探索脈絡。試法模板保存一組新增紀錄的預設，可釘選、封存、快速「＋紀錄」，並按試法關聯統計歷程；紀錄可不關聯任何一項。紀錄及模板可保存素材連結，探索紀錄可作為作品來源。
* **研究問題與滋養感受**：實驗場保留跨研究領域的研究問題集合，以「遇到什麼困難與挑戰？」引導提問、選填「分析/解方」及「想感到／不想感到＋期待感受」；好奇或探索型問題也可建立。有設定感受的卡片在底列提供可收回、可改選的三類回饋圖示，「＋紀錄」及紀錄歷程另由使用者主動開啟，不強制寫心得。
* **創作台**：作品分為「主專注／構思／已寫稿件」三個純文字區域，提供獨立自動儲存、衝突保護、複製與文字下載；選擇外部文件來源時，站內三區仍可使用。
* **展覽館**：保存已完成成果、試煉嘗試與價值產出；關聯作品可依主要稿件來源閱讀站內已寫稿件，或開啟外部文件。
* **素材連結**：探索紀錄、試法模板、作品、展品與收益各自保存參考資料，支援完整 HTTP／HTTPS 網址與中文網域。刪除原卡片不連動刪除素材，連結可能失效；不提供跨區收藏選擇器或即時卡片預覽。

切換工作區不刪資料，也不清除未同步作品草稿。登入優先返回合法站內原目標；沒有原目標時進入收藏今日回流。功能規則、部署與待驗收項目見下方設計文件。

今日閱讀模式與圖片檢視擴充目前暫緩，今日五張一批的操作維持不變；兩工作區及總覽資料拆分已實作，不代表其他總覽重整草稿都已採用。外部相簿可作為連結保存，不代表已提供圖片上傳或 Google 相簿串接。

---

## 🛠️ 技術選型 (Tech Stack)

本專案採用全端架構開發，模組技術選型如下：

| 領域 | 技術與工具 |
| :--- | :--- |
| **後端 (Backend)** | Java 21, Spring Boot 4.x, Spring Security |
| **前端 (Frontend)** | Vue 3, TypeScript, Vite |
| **資料庫 (DB)** | PostgreSQL |
| **容器化 (Infra)** | Docker, Docker Compose |
| **狀態管理** | TanStack Query（伺服器資料）、Pinia（本機狀態） |

---

## 🚀 快速開始 (Getting Started)

本專案採用 Monorepo 架構，包含後端服務與前端介面。

### 前置需求
* [Docker Desktop](https://www.docker.com/products/docker-desktop/)（確保 Docker Daemon 已啟動，用於運行本機 PostgreSQL 與後端整合測試容器；以下後端由 Gradle 啟動）
* [Java 21 JDK](https://adoptium.net/)
* [Node.js](https://nodejs.org/)（依目前 Vite 的需求：20.x 至少 20.19，或 22.12 以上；建議使用符合此條件的 LTS 版本）

### 環境設定
在專案根目錄建立 `.env` 檔案（可參考 `.env.example`），資料庫設定須與實際使用的 PostgreSQL 一致：

```bash
# 範例內容
POSTGRES_USER=echo_user
POSTGRES_PASSWORD=your_secure_password
POSTGRES_DB=echogallery
DB_USERNAME=echo_user
DB_PASSWORD=your_secure_password
JWT_SECRET=replace_with_a_random_secret_at_least_32_bytes
```

以上密碼與 JWT 值須自行替換。Docker Compose 會讀取根目錄 `.env` 來設定 PostgreSQL；直接用 IDE 或 Gradle 啟動後端時，須另外將 `DB_USERNAME`、`DB_PASSWORD` 與 `JWT_SECRET` 設為該程序的環境變數，Gradle 不會自動載入根目錄 `.env`。未設定 `DB_USERNAME`／`DB_PASSWORD` 時，後端會依序使用 `POSTGRES_USER`／`POSTGRES_PASSWORD`。

後端連線網址預設為 `jdbc:postgresql://localhost:5432/echogallery`；資料庫名稱或位置不同時，另外設定 `JDBC_DATABASE_URL`。正式環境的前端來源可用 `FRONTEND_URL` 設定；不要提交實際環境變數或密鑰。

### 啟動流程

#### 步驟 1: 啟動基礎設施 (Docker)
在專案根目錄下，先啟動 PostgreSQL；以下流程由本機 Gradle 啟動後端：

```bash
docker compose up -d postgres

```

啟動完成後，如果要關閉：

```bash
docker compose down
```

#### 步驟 2: 啟動後端

進入後端目錄並編譯執行：

首次建立資料庫或既有資料庫部署新版前，先核對 schema 與備份，再由維護者審閱並手動執行所需 SQL。目前本機與正式設定皆使用 `ddl-auto: validate`，只啟動 PostgreSQL 不會自動建立完整應用資料表。

空白資料庫須先取得與目前程式相容、經審閱的完整初始化結構；既有資料庫則依當前結構執行升級，兩者不能混用。本次隔離重構的 SQL 草稿處理既有舊資料，不是空白資料庫初始化腳本，也不是自動 migration。資料模型、切換順序與已完成／待驗收範圍統一見[收藏回流與探索創作詳細設計與實作計畫](docs/44_收藏回流與探索創作詳細設計與實作計畫.md)。SQL 草稿不納入 Git；程式測試通過不代表 Supabase 或其他環境已完成升級，不以啟動 ORM 自動改表取代人工確認。

```bash
cd echo-gallery-backend
./gradlew bootRun

```

Windows PowerShell 使用 `.\gradlew.bat bootRun`。

#### 步驟 3: 啟動前端

開啟新終端機，進入前端目錄：

```bash
cd echo-gallery-frontend
npm ci
npm run dev

```

### 驗證

前端於 `echo-gallery-frontend/` 執行 `npm run test:run` 與 `npm run build`；後端於 `echo-gallery-backend/` 執行 `.\gradlew.bat test`（其他 shell 使用 `./gradlew test`）。後端整合測試使用 Testcontainers，須有可用的 Docker。可見 UI 異動仍需另外驗收瀏覽器效果、窄螢幕與鍵盤操作。

---

## 🏗️ 專案架構 (Project Structure)

本專案遵循 Monorepo 設計，結構清晰：

```text
echo-gallery/
├── docs/                 # 技術文件與開發紀錄
│   ├── ECHO_GALLERY_MVP.md # MVP 產品規劃與需求設計
│   └── 00_docs-index.md    # 技術文件索引
├── echo-gallery-backend/ # Spring Boot 後端 API 服務
├── echo-gallery-frontend/# Vue 3 + TypeScript 前端應用
├── docker-compose.yml    # 環境基礎設施編排
└── README.md             # 專案入口文件

```

---

## 設計文件與開發紀錄

若需深入了解開發動機或 MVP 規劃等更多說明文件，請參閱以下文檔：

目前操作以現行產品設計基準對照程式碼，本次隔離重構的資料與驗證以詳細計畫為準。各功能文件保留設計演進，可能仍有重構前的收藏來源或目標描述，不直接當作目前入口或資料庫建置步驟。

* [產品設計與 MVP 規劃](docs/ECHO_GALLERY_MVP.md)：定位、需求初衷與決策演進。
* [設計系統](docs/DESIGN_SYSTEM.md)：全專案的排版、視覺及互動原則。
* [現行產品設計基準](docs/CURRENT_PRODUCT_DESIGN_BASELINE.md)：現行畫面、彈窗、操作流程與已辨識限制；與未實作提案分開閱讀。
* [收藏回流與探索創作詳細設計與實作計畫](docs/44_收藏回流與探索創作詳細設計與實作計畫.md)：兩工作區、泛用素材、功能退場、資料遷移與驗證進度；本次重構的唯一計畫文件。
* [奇珍展覽館需求與實作追蹤](docs/27_奇珍展覽館需求設計與實作追蹤.md)：展品、試煉及收益的設計背景與部署邊界；素材變更另見隔離重構計畫。
* [實驗場探索紀錄需求](docs/34_01_實驗場需求變更以探索紀錄卡片為中心.md)及[切換與人工驗收清單](docs/34_02_實驗場切換與人工驗收清單.md)：紀錄中心模型、資料轉換與切換邊界；後續研究問題與表單調整另見 P1 歷史規劃及現行產品設計基準。
* [實驗場試法模板與研究脈絡需求](docs/42_實驗場探索模板與研究脈絡需求改動說明.md)：研究領域、探索主題、試法模板與探索紀錄的關係、目前決策及尚待驗收事項；現行畫面仍以產品設計基準對照程式碼。
* [短期滋養與選擇彈性需求](docs/37_短期滋養與選擇彈性需求改動說明.md)：分期方向；實作演進分見[主題看板](docs/38_主題看板程式設計與實作規劃.md)、[滋養感受與任務牌（歷史名稱）](docs/39_P1滋養感受與任務牌程式設計與實作規劃.md)、[單卡沉浸閱讀與隨機漫遊](docs/40_P2單卡沉浸閱讀與隨機漫遊程式設計與實作規劃.md)。規劃內的待辦及早期命名不等於現行功能，最新行為見現行產品設計基準。
* [目標追蹤與復盤需求](docs/31_目標追蹤與復盤及目標看板需求說明.md)及[實作規劃](docs/32_目標追蹤與目標看板實作規劃.md)：已退場功能的歷史設計，不作為目前功能或資料庫建置依據。
* [作品純文字工作區設計](docs/33_作品純文字工作區設計說明.md)：三區編輯、外部文件來源、資料結構與驗收狀態。
* [開發紀錄索引](docs/00_docs-index.md)：其他歷史與技術文件；不直接視為現行規格。
