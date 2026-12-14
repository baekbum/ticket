import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { request } from 'node:https';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';

const envPath = process.argv[2];
assert(envPath, 'Usage: node infra/production/smoke.mjs PATH_TO_SMOKE_ENV');
const env = Object.fromEntries(readFileSync(envPath, 'utf8').trim().split(/\r?\n/).map(line => {
    const separator = line.indexOf('=');
    return [line.slice(0, separator), line.slice(separator + 1)];
}));
assert.match(env.TICKSY_PROJECT_NAME ?? '', /^ticksy-smoke-[a-f0-9]{8}$/);
assert.equal(env.TICKSY_HTTPS_BIND, '127.0.0.1');
const mode = env.TICKSY_SMOKE_MODE ?? 'production';
assert(['production', 'production-local'].includes(mode), 'Unknown smoke mode');
const local = mode === 'production-local';
const compose = fileURLToPath(new URL(local ? '../production-local/compose.yml' : './compose.yml', import.meta.url));
const composeArgs = ['compose', '--project-name', env.TICKSY_PROJECT_NAME, '--env-file', envPath, '-f', compose];
if (process.argv[3]) composeArgs.push('-f', process.argv[3]);
const ca = readFileSync(env.TICKSY_INGRESS_CA_FILE);
const nonce = randomBytes(5).toString('hex');
const buyer = 'smoke' + nonce;
const administrator = 'admin' + nonce;
const password = 'Smoke!' + randomBytes(12).toString('hex');

function docker(args, input) {
    const result = spawnSync('docker', args, { encoding: 'utf8', input, timeout: 360_000 });
    assert.equal(result.status, 0, result.error?.message || result.stderr?.trim() || 'Docker command failed');
    return result.stdout.trim();
}

function dc(...args) {
    return docker([...composeArgs, ...args]);
}

function sql(database, statement) {
    if (local) {
        return docker([...composeArgs, 'exec', '-T', 'shared-db', 'sh', '-ec', [
            'service=$(printf "%s" "$1" | tr "-" "_");',
            'key=$(printf "%s_DB_PASSWORD" "$service" | tr "[:lower:]" "[:upper:]");',
            'PGPASSWORD=$(printenv "$key") exec psql -XqAt -v ON_ERROR_STOP=1',
            '-h 127.0.0.1 -U "${service}_app" -d "$POSTGRES_DB"',
        ].join(' '), '_', database], statement);
    }
    if (database === 'ticket') {
        return docker([...composeArgs, 'exec', '-T', 'ticket-db-1',
            'sh', '-ec', 'PGPASSWORD="$TICKET_DB_PASSWORD" exec psql -XqAt -v ON_ERROR_STOP=1 -h ticket-db-proxy -p 5000 -U ticket_app -d ticket'], statement);
    }
    return docker([...composeArgs, 'exec', '-T', database + '-db',
        'sh', '-ec', 'exec psql -XqAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'], statement);
}

async function api(path, { method = 'GET', payload, token, headers = {} } = {}) {
    const body = payload == null ? null : Buffer.isBuffer(payload) ? payload : Buffer.from(JSON.stringify(payload));
    return new Promise((resolve, reject) => {
        const req = request({
            hostname: '127.0.0.1', port: Number(env.TICKSY_HTTPS_PORT), servername: env.TICKSY_PUBLIC_HOST,
            path, method, ca, headers: {
                Host: env.TICKSY_PUBLIC_HOST,
                ...(token ? { Authorization: 'Bearer ' + token } : {}),
                ...(body ? { 'Content-Type': 'application/json', 'Content-Length': body.length } : {}),
                ...headers,
            },
        }, response => {
            const buffers = [];
            response.on('data', bytes => buffers.push(bytes));
            response.on('end', () => resolve({ status: response.statusCode, body: Buffer.concat(buffers) }));
            response.on('error', reject);
        });
        req.setTimeout(20_000, () => req.destroy(new Error('HTTPS timeout at ' + path)));
        req.on('error', reject);
        req.end(body ?? undefined);
    });
}

async function json(path, options) {
    const response = await api(path, options);
    assert.equal(response.status, 200, path + ' returned ' + response.status + ' ' + response.body.toString().slice(0, 200));
    return JSON.parse(response.body);
}

async function until(message, execute) {
    let cause;
    for (let attempt = 0; attempt < 30; attempt++) {
        try {
            const result = await execute();
            if (result) return result;
        } catch (error) {
            cause = error;
        }
        await delay(2_000);
    }
    throw new Error(message, { cause });
}

async function login(userId, admin = false) {
    return (await json('/auth/api/v1/' + (admin ? 'admin/login' : 'login'), {
        method: 'POST', payload: { userId, password }
    })).accessToken;
}

await until('Ingress health', async () => (await api('/health')).status === 200);
assert.equal((await api('/')).status, 200);
assert.equal((await api('/admin/')).status, 200);
assert.equal((await api('/ticket/actuator/health')).status, 404);
assert.equal((await api('/support/internal/explanation-attachments/' + randomUUID())).status, 404);
assert([401, 403].includes((await api('/admin-api/api/v1/manage/monitoring/failure-metrics')).status));
const ingress = dc('ps', '-q', 'ingress');
const listeners = JSON.parse(docker(['inspect', '--format', '{{json .HostConfig.PortBindings}}', ingress]));
assert.deepEqual(Object.keys(listeners), ['443/tcp']);
console.log('External HTTPS, admin SPA and private path checks passed');

await json('/user/api/v1/signup', {
    method: 'POST', payload: {
        userId: buyer, password, name: 'Smoke Buyer', phoneNumber: '010' + String(Date.now()).slice(-8),
        email: buyer + '@example.test', birthDate: '1995-01-01',
    },
});
const userToken = await until('Login after Kafka provisioning', () => login(buyer));
sql('auth', `INSERT INTO auth(id,user_id,password,role,status)
    SELECT 2000000000 + id, '${administrator}', password, 'ROLE_ADMIN', 'ACTIVE'
    FROM auth WHERE user_id = '${buyer}';`);
const adminToken = await login(administrator, true);
const monitoring = '/admin-api/api/v1/manage/monitoring/failure-metrics';
assert.equal((await api(monitoring, { token: userToken })).status, 403);
assert.equal((await api(monitoring, { token: adminToken })).status, 200);
const merchantHash = createHash('sha256').update(env.APP_PG_CREDENTIAL_KEY).digest('hex');
sql('payment-gateway', `INSERT INTO merchants(merchant_id,merchant_name,status,credential_hash,
    notification_contract,notification_target_key)
    VALUES (1,'Ticksy smoke','ACTIVE','${merchantHash}','PAYMENT_NOTIFICATION_V1','ticksy')
    ON CONFLICT (merchant_id) DO UPDATE SET credential_hash=EXCLUDED.credential_hash;`);
console.log('Signup, Kafka account provisioning, user and administrator login passed');

const eventId = Number(sql('ticket', `INSERT INTO events(artist_name,title,event_group_code,venue,
    event_date_time,sale_start_at,sale_end_at,total_seats,available_seats,status,
    max_tickets_per_person,genre,region,theme,captcha_enabled,queue_admission_size)
    VALUES ('Smoke','Smoke','${buyer}','Smoke venue',now()+interval '30 days',now()-interval '1 day',
    now()+interval '1 day',1,1,'ON_SALE',2,'CONCERT','SEOUL','IDOL',false,2) RETURNING event_id;`));
assert(eventId > 0);
const seatId = Number(sql('ticket', `WITH area AS (
    INSERT INTO areas(event_id,area_name,layout_key,grade,price,status)
    VALUES (${eventId},'A','A','R',10000,'ACTIVE') RETURNING area_id
) INSERT INTO seats(event_id,area_id,zone,seat_row,seat_col,grade,price,status)
    SELECT ${eventId},area_id,'A',1,1,'R',10000,'AVAILABLE' FROM area RETURNING seat_id;`));
assert(seatId > 0);
const seats = [{ id: seatId, zone: 'A', row: 1, col: 1 }];
const warmup = await api('/ticket/api/v1/manage/seat/cache/warm-up/event/' + eventId,
    { method: 'POST', token: adminToken });
assert.equal(warmup.status, 200);

const queuePath = '/queue/api/v1/queue/events/' + eventId;
const waiting = await until('Queue policy propagation', () =>
    json(queuePath + '/enter', { method: 'POST', token: userToken }));
const status = await until('Queue admission', async () => {
    const result = await json(queuePath + '/status', { token: userToken, headers: { 'X-Waiting-Token': waiting.token } });
    return result.status === 'READY' && result;
});
const active = { 'X-Active-Token': status.token };
const occupied = await json('/ticket/api/v1/seat/occupy', {
    method: 'POST', token: userToken, headers: active,
    payload: { eventId, seats, maxTicketsPerPerson: 2, eventGroupCode: buyer, ticketLimitScope: 'PER_EVENT' },
});
const checkout = { orderId: occupied.orderId, eventId, seats };
const prepared = await json('/ticket/api/v1/checkout/prepare',
    { method: 'POST', token: userToken, headers: active, payload: checkout });
const reservation = await json('/ticket/api/v1/checkout/confirm', {
    method: 'POST', token: userToken, headers: active,
    payload: { ...checkout, paymentMethod: 'CREDIT_CARD', idempotencyKey: prepared.idempotencyKey },
});
assert(reservation.reservationId, 'Checkout did not return a reservation');
await json('/ticket/api/v1/reservation/select/id/' + reservation.reservationId, { token: userToken });
await until('Audit log for seat hold', async () => {
    const logs = await json('/audit/api/v1/audit-log/select', {
        method: 'POST', token: adminToken, payload: { actorId: buyer, action: 'SEAT_OCCUPY', page: 0, size: 20 },
    });
    return logs.content?.length > 0;
});
console.log('Queue, seat hold, pending card reservation and admin audit query passed');

const ticketIds = dc('ps', '-q', 'ticket-service').split(/\s+/);
const queueIds = dc('ps', '-q', 'queue-service').split(/\s+/);
assert.equal(ticketIds.length, local ? 1 : 2);
assert.equal(queueIds.length, local ? 1 : 3);
const ticketRoute = '/ticket/api/v1/event/select/id/' + eventId;
const ticketFile = 'smoke-' + nonce + '.txt';
docker(['exec', '-i', ticketIds[0], 'sh', '-ec', 'cat > "/app/uploads/$1"', '_', ticketFile], nonce);
if (local) {
    await json(ticketRoute);
} else {
    for (let n = 0; n < 9; n++) {
        await json(ticketRoute);
        await api(queuePath + '/status', { token: userToken, headers: { 'X-Waiting-Token': waiting.token } });
    }
    const ingressLogs = dc('logs', '--no-color', 'ingress');
    for (const [route, count] of [[ticketRoute, 2], [queuePath + '/status', 3]]) {
        const addresses = new Set(ingressLogs.split('\n').filter(line => line.includes(route + '"'))
            .map(line => /upstream=(\S+)/.exec(line)?.[1]).filter(address => address && address !== '-'));
        assert(addresses.size >= count, route + ' did not reach every replica');
    }
    assert.equal(docker(['exec', ticketIds[1], 'cat', '/app/uploads/' + ticketFile]), nonce);
    for (const id of [ticketIds[0], queueIds[0]]) docker(['stop', '--time', '15', id]);
    try {
        await until('Ticket replica failover', () => json(ticketRoute));
        await until('Queue replica failover', async () => {
            const probe = await api(queuePath + '/status', { token: userToken, headers: { 'X-Waiting-Token': waiting.token } });
            return probe.status < 500;
        });
    } finally {
        docker(['start', ticketIds[0], queueIds[0]]);
    }
    console.log('All replica routes, failover and cross-replica ticket file reads passed');
}

const caseId = Number(sql('audit', `WITH detection AS (
    INSERT INTO ticketing_detection_log(event_id,user_id,session_key_hash,detection_type)
    VALUES (${eventId},'${buyer}',lpad('${nonce}',64,'0'),'PREPARE_TOO_FAST') RETURNING id
) INSERT INTO ticketing_explanation(status,detection_log_id,explanation_requested_at,current_round)
    SELECT 'EXPLANATION_REQUESTED',id,now(),1 FROM detection RETURNING id;`));
assert(caseId > 0);
const casePath = '/audit/api/v1/ticketing-explanations/me/' + caseId;
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAASSURBVBhXY2Bg+P8fSMAAAwMAHPUB/xQxOT0AAAAASUVORK5CYII=', 'base64');
const boundary = 'ticksy-' + nonce;
const multipart = Buffer.concat([
    Buffer.from('--' + boundary + '\r\nContent-Disposition: form-data; name="submission"\r\nContent-Type: application/json\r\n\r\n'
        + JSON.stringify({ round: 1, body: 'Smoke explanation' })
        + '\r\n--' + boundary + '\r\nContent-Disposition: form-data; name="files"; filename="smoke.png"\r\nContent-Type: image/png\r\n\r\n'),
    png, Buffer.from('\r\n--' + boundary + '--\r\n'),
]);
const submitted = await api(casePath + '/submissions', {
    method: 'POST', token: userToken, payload: multipart,
    headers: { 'Content-Type': 'multipart/form-data; boundary=' + boundary },
});
assert.equal(submitted.status, 200, submitted.body.toString().slice(0, 200));
const detail = await json(casePath, { token: userToken });
const attachmentId = Number(detail.submissions[0].attachments[0].id);
assert(attachmentId > 0);
const storageKey = sql('audit', `SELECT storage_key FROM ticketing_explanation_attachment
    WHERE id=${attachmentId} AND content IS NULL;`);
assert.match(storageKey, /^support:[0-9a-f-]{36}$/);
dc('exec', '-T', 'support-service', 'test', '-s', '/app/uploads/explanations/' + storageKey.slice('support:'.length));
const legacyId = Number(sql('audit', `INSERT INTO ticketing_explanation_attachment
    (submission_id,storage_key,original_name,content_type,size_bytes,content)
    SELECT submission_id,'legacy-${nonce}','legacy.png','image/png',${png.length},decode('${png.toString('hex')}','hex')
    FROM ticketing_explanation_attachment WHERE id=${attachmentId} RETURNING id;`));
assert(legacyId > 0);
const download = async id => {
    const response = await api(casePath + '/attachments/' + id, { token: userToken });
    assert.equal(response.status, 200);
    assert.deepEqual(response.body, png);
};
await download(attachmentId);
await download(legacyId);
if (!local) {
    dc('up', '-d', '--no-deps', '--force-recreate', '--wait', '--wait-timeout', '240',
        'ticket-db-1', 'ticket-service', 'support-service');
    await until('Reservation retained after database recreation', () =>
        json('/ticket/api/v1/reservation/select/id/' + reservation.reservationId, { token: userToken }));
}
const file = await api('/ticket/uploads/' + ticketFile);
assert.equal(file.body.toString(), nonce);
await download(attachmentId);
await download(legacyId);
console.log(local
    ? 'Local ticket and explanation upload reads passed'
    : 'Explanation upload and database plus both file volumes retained after recreation');
