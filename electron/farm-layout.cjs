const fs = require('node:fs');
const path = require('node:path');

const MIN_WIDTH = 500;
const MAX_WIDTH = 1200;
const HEIGHT = 128;
const clamp = (value, min, max) => Math.min(max, Math.max(min, value));

function validPreference(value) {
    return value && Number.isFinite(value.widthRatio) && value.widthRatio > 0 && value.widthRatio <= 1
            && Number.isFinite(value.positionRatio) && value.positionRatio >= 0 && value.positionRatio <= 1;
}

function boundsForArea(area, preference) {
    const saved = validPreference(preference) ? preference : {widthRatio: 1, positionRatio: 0.5};
    const width = clamp(Math.round(area.width * saved.widthRatio), Math.min(MIN_WIDTH, area.width), Math.min(MAX_WIDTH, area.width));
    const height = Math.min(HEIGHT, area.height);
    return {
        x: area.x + Math.round((area.width - width) * saved.positionRatio),
        y: area.y + area.height - height,
        width,
        height,
    };
}

function adjustBounds(start, area, mode, delta) {
    const minWidth = Math.min(MIN_WIDTH, area.width);
    const rightLimit = area.x + area.width;
    const maxWidth = Math.min(MAX_WIDTH, area.width);
    const right = start.x + Math.min(start.width, maxWidth);
    let x = start.x;
    let width = Math.min(start.width, maxWidth);
    if (mode === 'move') x = clamp(start.x + delta, area.x, rightLimit - width);
    else if (mode === 'left') {
        x = clamp(start.x + delta, Math.max(area.x, right - maxWidth), right - minWidth);
        width = right - x;
    } else if (mode === 'right') width = clamp(width + delta, minWidth, Math.min(maxWidth, rightLimit - start.x));
    const height = Math.min(HEIGHT, area.height);
    return {x: Math.round(x), y: area.y + area.height - height, width: Math.round(width), height};
}

function preferenceFromBounds(bounds, area) {
    const space = area.width - bounds.width;
    return {
        widthRatio: bounds.width / area.width,
        positionRatio: space > 0 ? clamp((bounds.x - area.x) / space, 0, 1) : 0.5,
    };
}

function createLayoutStore(directory) {
    const file = path.join(directory, 'farm-layout.json');
    let displays = {};
    try {
        const parsed = JSON.parse(fs.readFileSync(file, 'utf8'));
        displays = Object.fromEntries(Object.entries(parsed.displays || {}).filter(([id, value]) => /^-?\d+$/.test(id) && validPreference(value)));
    } catch (error) {
        if (error.code !== 'ENOENT') console.warn('농장 배치 설정을 불러오지 못해 기본 배치를 사용합니다.');
    }
    return {
        get: (id) => displays[String(id)],
        save(id, preference) {
            if (!validPreference(preference)) throw new Error('Invalid farm layout');
            const next = {...displays, [String(id)]: preference};
            fs.mkdirSync(directory, {recursive: true});
            fs.writeFileSync(file + '.tmp', JSON.stringify({displays: next}, null, 2));
            fs.renameSync(file + '.tmp', file);
            displays = next;
        },
    };
}

module.exports = {boundsForArea, adjustBounds, preferenceFromBounds, createLayoutStore};
