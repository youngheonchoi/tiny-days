// Explicit routes keep renderer-supplied IDs out of arbitrary main-process URLs.
function friendRoute(operation, payload = {}) {
    const uuid = key => {
        const value = payload[key];
        if (typeof value !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value)) throw new Error('친구 정보를 확인해주세요.');
        return value;
    };
    const reads = {friends: 'friends', 'friend-status': 'friends/status', 'friend-toys': 'friends/toys', 'friend-news': 'friends/news'};
    if (Object.hasOwn(reads, operation)) return {path: reads[operation]};
    if (operation === 'friend-request') {
        if (typeof payload.code !== 'string' || !/^[A-Za-z0-9]{16}$/.test(payload.code.trim())) throw new Error('친구 코드를 확인해주세요.');
        return {path: 'friends/requests', body: {code: payload.code.trim()}};
    }
    if (operation === 'friend-read') {
        if (typeof payload.through !== 'string' || !Number.isFinite(Date.parse(payload.through))) throw new Error('소식을 다시 확인해주세요.');
        return {path: 'friends/news/read', body: {through: payload.through}};
    }
    if (operation === 'friend-collect') return {path: 'friends/gifts/' + uuid('id') + '/collect', body: {}};
    if (operation === 'friend-visit') return {path: 'friends/' + uuid('id') + '/farm'};
    if (operation === 'friend-pet') return {path: 'friends/' + uuid('id') + '/animals/' + uuid('animalId') + '/pet', body: {}};
    if (operation === 'friend-send') return {path: 'friends/' + uuid('id') + '/gift', body: {itemId: uuid('itemId'), requestId: uuid('requestId')}};
    if (['friend-accept', 'friend-decline', 'friend-remove', 'friend-greet'].includes(operation)) return {path: 'friends/' + uuid('id') + '/' + operation.slice(7), body: {}};
    throw new Error('허용되지 않은 친구 요청이에요.');
}
module.exports = {friendRoute};
