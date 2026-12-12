const productionApiBaseURL = 'https://tinydays.party/api/client';
const localApiBaseURL = 'http://localhost:8080/api/client';

function resolveClientApiBaseURL(isPackaged, override = process.env.TINY_DAYS_API_BASE_URL) {
    return override || (isPackaged ? productionApiBaseURL : localApiBaseURL);
}

module.exports = {resolveClientApiBaseURL};
