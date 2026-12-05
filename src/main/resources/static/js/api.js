/*
Các hàm fetch dùng chung: tập trung xử lý ApiResponse và SSE tại một nơi.
Sử dụng JavaScript thuần, không cần thư viện phụ thuộc.
*/
(function (global) {
    'use strict';

    class ApiError extends Error {
        constructor(body) {
            super((body && body.message) || 'Yêu cầu thất bại');
            this.name = 'ApiError';
            this.code = (body && body.code) || 'E009';
            this.status = (body && body.status) || 0;
            this.errors = (body && body.errors) || [];
        }
    }

    const networkError = () => new ApiError({ code: 'NETWORK', message: 'Không thể kết nối tới máy chủ' });

    async function toApiError(res) {
        try {
            const body = await res.json();
            if (body && body.success === false) return new ApiError(body);
        } catch (_) { /* Phản hồi không phải JSON. */ }
        return new ApiError({
            code: 'E009',
            status: res.status,
            message: 'Phản hồi không hợp lệ (HTTP ' + res.status + ')'
        });
    }

    async function getJson(url, options) {
        let res;
        try {
            res = await fetch(url, Object.assign({ headers: { Accept: 'application/json' } }, options));
        } catch (error) {
            if (error && error.name === 'AbortError') throw error;
            throw networkError();
        }
        if (!res.ok) throw await toApiError(res);
        const body = await res.json();
        if (!body.success) throw new ApiError(body);
        return body.data;
    }

    async function putJson(url, payload) {
        let res;
        try {
            res = await fetch(url, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify(payload)
            });
        } catch (_) {
            throw networkError();
        }
        if (!res.ok) throw await toApiError(res);
        const body = await res.json();
        if (!body.success) throw new ApiError(body);
        return body.data;
    }

    async function postJson(url, payload) {
        let res;
        try {
            res = await fetch(url, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: payload == null ? undefined : JSON.stringify(payload)
            });
        } catch (_) {
            throw networkError();
        }
        if (!res.ok) throw await toApiError(res);
        const body = await res.json();
        if (!body.success) throw new ApiError(body);
        return body.data;
    }

    /** Gửi JSON và trả về Response thô để đọc SSE. Lỗi trước khi bắt đầu luồng sẽ được chuyển thành ApiError. */
    async function openStream(url, payload, signal) {
        let res;
        try {
            res = await fetch(url, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
                body: JSON.stringify(payload),
                signal: signal
            });
        } catch (e) {
            if (e && e.name === 'AbortError') throw e;
            throw networkError();
        }
        if (!res.ok) throw await toApiError(res);
        return res;
    }

    function parseBlock(block) {
        let event = 'message';
        const data = [];
        for (const line of block.split('\n')) {
            if (line.startsWith(':')) continue;
            if (line.startsWith('event:')) event = line.slice(6).trim();
            else if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''));
        }
        return data.length ? { event: event, data: data.join('\n') } : null;
    }

    /** Trình sinh bất đồng bộ, lần lượt đọc { event, data } từ nội dung phản hồi SSE. */
    async function* readSse(res) {
        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buf = '';
        try {
            while (true) {
                const { value, done } = await reader.read();
                if (done) break;
                buf = (buf + decoder.decode(value, { stream: true })).replace(/\r\n/g, '\n');
                let idx;
                while ((idx = buf.indexOf('\n\n')) !== -1) {
                    const evt = parseBlock(buf.slice(0, idx));
                    buf = buf.slice(idx + 2);
                    if (evt) yield evt;
                }
            }
        } finally {
            reader.cancel().catch(function () {});
        }
    }

    global.Api = {
        ApiError: ApiError,
        getJson: getJson,
        postJson: postJson,
        putJson: putJson,
        openStream: openStream,
        readSse: readSse
    };
})(window);
