# EventKit

방송·이벤트 서버용 타이머, 점수, 순위, 보상 플러그인 (Paper / Spigot / Purpur 1.20 ~ 26.4, Java 21 이상).

![EventKit 플레이 화면: 보스바 타이머, 사이드바 순위, 처치 점수, 종료 후 순위 발표와 보상](media/demo.gif)

*Minecraft 1.21.11 클라이언트 + Paper 서버에서 녹화. alex·steve·minji는 테스트용 봇입니다.*

## 기능
- `/eventkit start [시간]`: 이벤트 시작. 보스바에 남은 시간, 사이드바에 실시간 순위가 뜹니다. 시간 형식: `90`, `5m`, `1m30s` (기본 5분)
- 다른 플레이어를 처치하면 점수 (`points-per-kill`)
- `/eventkit add <플레이어> <점수>`: 관리자가 점수 지급·차감 (미션, 퀴즈 정답 등)
- `/eventkit top`: 현재 순위
- `/eventkit stop`: 중지 (보상 없음)
- `/eventkit reload`: 설정 다시 읽기
- 시간이 끝나면 순위를 발표하고 `config.yml`의 순위별 보상 명령어를 실행합니다
- 모든 문구는 `config.yml`에서 바꿀 수 있습니다 (`&` 색 코드)
- 권한: `eventkit.admin` (기본 OP), 별칭 `/ek`

## 다운로드
[EventKit-1.0.1.jar](releases/EventKit-1.0.1.jar)

## 빌드
```
gradle build   # build/libs/EventKit-1.0.0.jar
```

## 확인한 것
- 단위 테스트: 순위 정렬(동점은 이름순), 시간 형식, 타이머 종료
- Paper 1.21.1, 26.3, 26.4.1 서버에서 콘솔로 실행: 시작, 점수 지급, 순위, 자동 종료와 보상 명령어 실행, 중복 시작 거부, 잘못된 시간 거부, 중지
- Paper 1.21.11 서버에 봇 3명 접속 (`client-test/`, mineflayer): 보스바 남은 시간, 사이드바 순위, 처치 시 점수(+1), 관리자 점수 지급 반영, 늦게 들어온 플레이어에게도 보스바·사이드바 표시, 종료 후 보스바·사이드바 제거, 2위 보상(금괴 5개) 지급까지 확인

```
cd client-test && npm install
node test.js <서버 폴더(paper.jar, plugins/EventKit.jar, online-mode=false)> <java 경로>
```

## 라이선스
MIT

---

## English

Event timer, points, live ranking and rewards for broadcast and event servers. Paper / Spigot / Purpur 1.20 – 26.4, Java 21+.

Screenshots: [running](media/screen_running.png) · [results and rewards](media/screen_result.png) · demo GIF above (recorded on a Minecraft 1.21.11 client with a Paper server; alex, steve and minji are test bots).

- `/eventkit start [time]` – start an event with a boss bar countdown and a live sidebar ranking (`90`, `5m`, `1m30s`; default 5 minutes)
- Player kills give points (`points-per-kill`)
- `/eventkit add <player> <points>` – give or remove points (quests, quizzes…)
- `/eventkit top`, `/eventkit stop`, `/eventkit reload`
- When time runs out, the ranking is announced and per-rank reward commands from `config.yml` run
- Every message is editable. English messages: copy `plugins/EventKit/config_en.yml` over `config.yml`, then `/eventkit reload`
- Permission `eventkit.admin` (op by default), alias `/ek`

Tested with unit tests, console runs on Paper 1.21.1 / 26.3 / 26.4.1, and a 3-bot client test on Paper 1.21.11 (`client-test/`).

Custom plugin commissions: Discord `gegen.dev`. AI tools were used to write this plugin.
