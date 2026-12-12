const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {resolveClientApiBaseURL} = require('../electron/runtime-config.cjs');
const {createClientAuth} = require('../electron/client-auth.cjs');

test('packaged app uses production for policy links and clears the session only after successful withdrawal', async () => {
    const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'tiny-days-prod-'));
    const sessionFile = path.join(directory, 'client-session.enc');
    const token = 'a'.repeat(43);
    fs.writeFileSync(sessionFile, token);
    let withdrawalAllowed = false;
    const safeStorage = {
        isAsyncEncryptionAvailable: async () => true,
        decryptStringAsync: async bytes => ({result: bytes.toString()}),
        encryptStringAsync: async value => Buffer.from(value)
    };
    const opened = [];
    try {
        const auth = await createClientAuth({
            directory,
            baseURL: resolveClientApiBaseURL(true, ''),
            safeStorage,
            openExternal: async url => opened.push(url),
            request: async (url, options) => {
                const target = new URL(url);
                assert.equal(target.origin, 'https://tinydays.party');
                assert.equal(options.headers.Authorization, `Bearer ${token}`);
                if (target.pathname === '/api/client/me') return Response.json({authenticated: true});
                assert.equal(target.pathname, '/api/client/me/withdraw');
                assert.equal(options.method, 'POST');
                assert.deepEqual(JSON.parse(options.body), {confirmation: '회원탈퇴'});
                return new Response(null, {status: withdrawalAllowed ? 204 : 500});
            }
        });
        await auth.handle('open-policy', {page: 'privacy'});
        assert.deepEqual(opened, ['https://tinydays.party/privacy']);
        await assert.rejects(auth.handle('withdraw-account', {confirmation: '회원탈퇴'}));
        assert.equal(fs.existsSync(sessionFile), true);
        withdrawalAllowed = true;
        await auth.handle('withdraw-account', {confirmation: '회원탈퇴'});
        assert.equal(fs.existsSync(sessionFile), false);
        assert.equal(auth.getProfile().authenticated, false);
    } finally {
        fs.rmSync(directory, {recursive: true, force: true});
    }
});

test('unpackaged development stays local and explicit runtime overrides remain available', () => {
    assert.equal(resolveClientApiBaseURL(false, ''), 'http://localhost:8080/api/client');
    assert.equal(resolveClientApiBaseURL(true, 'https://staging.example.com/api/client'), 'https://staging.example.com/api/client');
});
