// Spring Boot API adapter. No credentials or mock authentication are stored here.
const baseURL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/$/, '');

export class ApiError extends Error {
    constructor(public status: number, message: string) {
        super(message);
    }
}

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
    if (!path.startsWith('/') || path.startsWith('//')) throw new Error('API path must start with a single slash.');
    const response = await fetch(`${baseURL}${path}`, {
        ...options,
        credentials: 'include',
        headers: {...(options.body ? {'Content-Type': 'application/json'} : {}), ...options.headers},
        signal: options.signal || AbortSignal.timeout(10_000),
    });
    if (!response.ok) throw new ApiError(response.status, `요청에 실패했습니다. (${response.status})`);
    if (response.status === 204) return undefined as T;
    return response.json() as Promise<T>;
}
