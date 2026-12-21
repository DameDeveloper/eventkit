// EventKit 클라이언트 확인: 봇 2개 접속 → 이벤트 시작 → alex가 bob 처치 → 보스바·사이드바·점수·종료 확인
const mineflayer = require('mineflayer');
const { spawn } = require('child_process');
const S = process.argv[2], JAVA = process.argv[3];
const results = {};
const srv = spawn(JAVA, ['-Dstdout.encoding=UTF-8', '-Xmx1G', '-jar', 'paper.jar', '--nogui'], { cwd: S });
let log = '';
srv.stdout.on('data', d => { log += d; });
const cmd = c => srv.stdin.write(c + '\n');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const strip = s => String(s).replace(/§./g, '');

(async () => {
  while (!/Done \(/.test(log)) await sleep(500);
  const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: 'localhost', port: 25565, username: name, version: '1.21.11' }); b.once('spawn', () => res(b)); b.on('error', e => console.log(name, 'error', e.message)); });
  const alex = await mk('alex'); const bob = await mk('bob');
  const chat = [];
  alex.on('messagestr', m => chat.push(strip(m)));
  const bars = [];
  alex.on('bossBarCreated', b => bars.push(b)); alex.on('bossBarUpdated', b => bars.push(b));
  await sleep(1000);
  cmd('gamemode survival alex'); cmd('gamemode survival bob');
  cmd('tp bob 0 -60 0'); cmd('tp alex 1 -60 0');
  cmd('give alex netherite_sword'); cmd('effect give alex strength 60 10');
  cmd('eventkit start 20');
  await sleep(2500);
  results.bossbar = bars.length ? strip(bars.at(-1).title.toString()) : null;
  const side = () => { const sb = alex.scoreboard.sidebar; return sb ? { title: strip(sb.title), items: sb.items.map(i => `${strip(i.name)}=${i.value}`) } : null; };
  results.sidebarAtStart = side();
  // alex가 bob을 때림
  alex.setQuickBarSlot(0);
  for (let i = 0; i < 10 && bob.entity && bob.health > 0; i++) {
    const t = alex.players.bob?.entity; if (t) { await alex.lookAt(t.position.offset(0, 1.6, 0)); alex.attack(t); }
    await sleep(700);
  }
  await sleep(1500);
  results.sidebarAfterKill = side();
  cmd('eventkit add steve 3');
  await sleep(1000);
  results.sidebarAfterAdd = side();
  // 새로 들어온 플레이어도 보스바·사이드바를 받는지
  const carl = await mk('carl'); await sleep(1500);
  results.lateJoinSidebar = carl.scoreboard.sidebar ? strip(carl.scoreboard.sidebar.title) : null;
  results.lateJoinBossbar = Object.keys(carl._client ? (carl.bossBars || {}) : {}).length;
  while (!chat.some(m => m.includes('이벤트 종료'))) await sleep(500);
  await sleep(1500);
  results.endChat = chat.filter(m => /위 |종료|시작/.test(m));
  results.sidebarAfterEnd = side();
  results.alexGold = alex.inventory.items().filter(i => i.name === 'gold_ingot').reduce((a, i) => a + i.count, 0); results.giveLog = log.split('\n').filter(l => /Gave|No player/.test(l)).map(strip);
  results.bossbarAfterEnd = Object.keys(alex.bossBars || {}).length;
  console.log(JSON.stringify(results, null, 1));
  for (const b of [alex, bob, carl]) b.quit();
  cmd('stop');
  await sleep(4000); process.exit(0);
})().catch(e => { console.error(e); cmd('stop'); setTimeout(() => process.exit(1), 3000); });
setTimeout(() => { console.log('TIMEOUT', JSON.stringify(results)); console.log(log.slice(-2000)); cmd('stop'); process.exit(2); }, 240000);
