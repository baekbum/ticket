import assert from 'node:assert/strict';
import { spawn, spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { setTimeout as sleep } from 'node:timers/promises';

const envFile = process.argv[2];
assert(envFile, 'Usage: node infra/production/ticket-db/check-ha.mjs SMOKE_ENV [--app]');
const checkApp = process.argv.includes('--app');
const contents = readFileSync(envFile, 'utf8');
const project = /^TICKSY_PROJECT_NAME=(ticksy-smoke-[a-f0-9]{8})\r?$/m.exec(contents)?.[1];
assert(project && /^TICKSY_HTTPS_BIND=127\.0\.0\.1\r?$/m.test(contents), 'An isolated smoke environment is required.');
const compose = fileURLToPath(new URL('../compose.yml', import.meta.url));
const args = ['compose', '-p', project, '--env-file', envFile, '-f', compose];
const nodes = ['ticket-db-1', 'ticket-db-2', 'ticket-db-3'];
const probe = 'ha_probe_' + randomBytes(6).toString('hex');
const identify = 'SELECT host(inet_server_addr()), pg_is_in_recovery()';
const limit = 120_000;
const inactive = new Set();
let probeCreated = false;

function docker(...command) {
    return runDocker([...args, ...command]);
}

function runDocker(command) {
    const result = spawnSync('docker', command, { encoding: 'utf8', timeout: 90_000 });
    assert.equal(result.status, 0, result.error?.message ?? result.stderr?.trim());
    return result.stdout.trim();
}

function appIdentity() {
    const containers = docker('ps', '-q', 'ticket-service').split(/\s+/).sort();
    assert.equal(containers.length, 2);
    return runDocker(['inspect', '--format', '{{.Id}} {{.State.StartedAt}}', ...containers]);
}

function primaryBackedAppRequest() {
    const response = docker('exec', '-T', 'ingress', 'curl', '-fsS', '--max-time', '10',
        '--cacert', '/etc/nginx/certs/ca.pem', '--resolve', 'localhost:443:127.0.0.1',
        'https://localhost/ticket/api/v1/event/select?sort=latest&page=0&size=1');
    assert(Array.isArray(JSON.parse(response).content));
}

function sql(host, port, statement, role = 'ticket_app') {
    const client = nodes.find(node => !inactive.has(node));
    return docker('exec', '-T', client, 'sh', '-ec',
        'if [ "$4" = ticket_monitor ]; then PGPASSWORD="$TICKET_DB_MONITOR_PASSWORD"; else PGPASSWORD="$TICKET_DB_PASSWORD"; fi; ' +
        'export PGPASSWORD; PGCONNECT_TIMEOUT=4 PGOPTIONS="-c statement_timeout=8000" ' +
        'exec psql -XqAt -v ON_ERROR_STOP=1 -h "$1" -p "$2" -U "$4" -d ticket -c "$3"',
        '_', host, String(port), statement, role);
}

function writer(statement) {
    return sql('ticket-db-proxy', 5000, statement);
}

function reader(statement) {
    return sql('ticket-db-proxy', 5001, statement);
}

async function until(label, action) {
    const deadline = Date.now() + limit;
    let failure;
    do {
        try {
            return action();
        } catch (error) {
            failure = error;
            await sleep(1000);
        }
    } while (Date.now() < deadline);
    throw new Error(label, { cause: failure });
}

async function topology() {
    return until('Primary 1대와 Replica 2대가 모두 준비되어야 합니다.', () => {
        const states = nodes.map(node => sql(node, 5432, identify));
        const leaders = states.filter(state => state.endsWith('|f'));
        assert.equal(leaders.length, 1, states.join(', '));
        assert.equal(states.filter(state => state.endsWith('|t')).length, 2);
        const primary = nodes[states.indexOf(leaders[0])];
        assert.equal(writer(identify), leaders[0]);
        return primary;
    });
}

async function replicated(replicas, statement, expected) {
    await until('복제본에 쓰기 결과가 반영되어야 합니다.', () => {
        for (const replica of replicas) {
            assert.equal(sql(replica, 5432, statement), expected);
        }
    });
}

try {
    const primary = await topology();
    const replicas = nodes.filter(node => node !== primary);
    await until('두 Replica가 연결되고 한 대가 동기 복제 대상으로 선택되어야 합니다.', () => {
        const streaming = sql(primary, 5432, "SELECT count(*), count(*) FILTER (WHERE sync_state='sync') " +
            "FROM pg_stat_replication WHERE state='streaming'", 'ticket_monitor');
        assert.equal(streaming, '2|1');
    });
    writer('CREATE TABLE ' + probe + ' (id int PRIMARY KEY, value text NOT NULL)');
    probeCreated = true;
    writer("INSERT INTO " + probe + " VALUES (1,'initial'),(2,'delete')");
    writer("UPDATE " + probe + " SET value='updated' WHERE id=1");
    writer('DELETE FROM ' + probe + ' WHERE id=2');
    const values = 'SELECT id, value FROM ' + probe + ' ORDER BY id';
    await replicated(replicas, values, '1|updated');
    const lag = sql(primary, 5432, 'SELECT application_name, sync_state, ' +
        'pg_wal_lsn_diff(pg_current_wal_lsn(), replay_lsn), replay_lag FROM pg_stat_replication ORDER BY application_name',
        'ticket_monitor');
    console.log('Replica별 이름, 동기 상태, 미반영 WAL 바이트, replay lag\n' + lag);
    assert.throws(() => sql(replicas[0], 5432, 'DELETE FROM ' + probe), /read-only/);
    await until('읽기 포트가 두 Replica로 연결을 분산해야 합니다.', () => {
        const targets = new Set(Array.from({ length: 4 }, () => reader(identify)));
        assert.equal(targets.size, 2, [...targets].join(', '));
        assert([...targets].every(target => target.endsWith('|t')));
    });
    console.log('복제 DML, Replica 쓰기 거절, 읽기 연결 분산 확인');
    const appBefore = checkApp ? appIdentity() : null;
    if (checkApp) {
        primaryBackedAppRequest();
    }

    const started = Date.now();
    docker('kill', primary);
    inactive.add(primary);
    const promoted = await until('Primary 자동 승격과 쓰기 연결 복구가 필요합니다.', () => {
        const result = writer(identify);
        assert(result.endsWith('|f'));
        const name = replicas.find(node => sql(node, 5432, identify) === result);
        assert(name, result);
        assert.equal(writer(values), '1|updated');
        const remaining = replicas.find(node => node !== name);
        assert.equal(sql(remaining, 5432, 'SELECT sender_host FROM pg_stat_wal_receiver', 'ticket_monitor'), name);
        return name;
    });
    // 트랜잭션을 불확실한 상태에서 되풀이하지 않도록 쓰기는 준비 확인 후 한 번만 보낸다.
    writer("INSERT INTO " + probe + " VALUES (3,'promoted')");
    console.log('Primary 장애 후 데이터 확인 및 새 쓰기 완료까지 ' + (Date.now() - started) + 'ms');
    if (checkApp) {
        await until('티켓 HTTP 요청이 Primary DB 새 연결에서 복구되어야 합니다.', primaryBackedAppRequest);
        assert.equal(appIdentity(), appBefore);
        console.log('Primary 종료부터 티켓 앱 재시작 없이 HTTPS 조회 성공 확인까지 ' + (Date.now() - started) + 'ms');
    }

    docker('start', primary);
    inactive.delete(primary);
    assert.equal(await topology(), promoted);
    const newReplicas = nodes.filter(node => node !== promoted);
    await replicated(newReplicas, values, '1|updated\n3|promoted');

    docker('stop', newReplicas[0]);
    inactive.add(newReplicas[0]);
    await until('남아 있는 Replica가 읽기 연결을 받아야 합니다.', () => {
        const remaining = sql(newReplicas[1], 5432, identify);
        assert(remaining.endsWith('|t'));
        assert.equal(reader(identify), remaining);
        const synchronous = sql(promoted, 5432,
            "SELECT count(*) FROM pg_stat_replication WHERE sync_state='sync' AND state='streaming'", 'ticket_monitor');
        assert.equal(synchronous, '1');
    });
    writer("INSERT INTO " + probe + " VALUES (4,'one replica')");
    console.log('기존 Primary 재합류 및 Replica 한 대 장애 시 읽기·쓰기 확인');

    docker('stop', newReplicas[1]);
    inactive.add(newReplicas[1]);
    await until('Replica가 없으면 읽기 포트가 Primary로 연결되어야 합니다.', () => {
        assert.equal(reader(identify), sql(promoted, 5432, identify));
        assert.equal(writer('SELECT count(*) FROM pg_stat_replication'), '0');
    });
    const waitingWrite = spawn('docker', [...args, 'exec', '-T', promoted, 'sh', '-ec',
        'PGPASSWORD="$TICKET_DB_PASSWORD" PGCONNECT_TIMEOUT=4 PGAPPNAME="$1" ' +
        'exec psql -XqAt -v ON_ERROR_STOP=1 -h ticket-db-proxy -p 5000 -U ticket_app -d ticket -c "$2"',
        '_', probe, "INSERT INTO " + probe + " VALUES (5,'sync resumed')"], { timeout: limit });
    const completion = new Promise(resolve => {
        waitingWrite.once('exit', code => resolve(code));
        waitingWrite.once('error', () => resolve(null));
    });
    await until('커밋 확인이 동기 Replica를 기다려야 합니다.', () => {
        assert.equal(writer("SELECT count(*) FROM pg_stat_activity WHERE application_name='" + probe +
            "' AND wait_event='SyncRep'"), '1');
    });
    docker('start', newReplicas[0]);
    inactive.delete(newReplicas[0]);
    assert.equal(await completion, 0);
    assert.equal(writer('SELECT count(*) FROM ' + probe + ' WHERE id=5'), '1');
    console.log('Replica 전체 중단 시 읽기 fallback, 동기 커밋 대기 및 복구 후 단일 저장 확인');
} finally {
    if (inactive.size > 0) {
        docker('start', ...inactive);
        inactive.clear();
    }
    if (probeCreated) {
        await topology();
        writer('DROP TABLE IF EXISTS ' + probe);
    }
}
