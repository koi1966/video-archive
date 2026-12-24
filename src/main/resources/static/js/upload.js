const CHUNK_SIZE = 8 * 1024 * 1024;
const MAX_RETRIES = 3;
const RETRY_DELAY_MS = 1500;

function getRecordId(button) {
    if (button.dataset.recordId) {
        return button.dataset.recordId;
    }

    const parts = window.location.pathname
        .split('/')
        .filter(function (part) {
            return part.length > 0;
        });

    const recordsIndex = parts.indexOf('records');
    if (recordsIndex === -1 || recordsIndex + 1 >= parts.length) {
        return null;
    }

    return parts[recordsIndex + 1];
}

function createUploadId() {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
        return crypto.randomUUID();
    }

    if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
        const bytes = new Uint8Array(16);
        crypto.getRandomValues(bytes);

        bytes[6] = (bytes[6] & 0x0f) | 0x40;
        bytes[8] = (bytes[8] & 0x3f) | 0x80;

        const hex = Array.from(bytes, function (b) {
            return b.toString(16).padStart(2, '0');
        }).join('');

        return [
            hex.slice(0, 8),
            hex.slice(8, 12),
            hex.slice(12, 16),
            hex.slice(16, 20),
            hex.slice(20)
        ].join('-');
    }

    throw new Error('Браузер не підтримує генерацію UUID.');
}

function sleep(ms) {
    return new Promise(function (resolve) {
        setTimeout(resolve, ms);
    });
}

function formatSpeed(bytesPerSecond) {
    if (!Number.isFinite(bytesPerSecond) || bytesPerSecond <= 0) {
        return '0.0 МБ/с';
    }
    const mbPerSecond = bytesPerSecond / (1024 * 1024);
    return mbPerSecond.toFixed(1) + ' МБ/с';
}

function formatRemainingTime(seconds) {
    if (!Number.isFinite(seconds) || seconds < 0) {
        return 'розрахунок...';
    }

    const totalSeconds = Math.ceil(seconds);
    if (totalSeconds < 60) {
        return totalSeconds + ' сек';
    }

    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const secs = totalSeconds % 60;

    if (hours > 0) {
        return hours + ' год ' + minutes + ' хв';
    }
    return minutes + ' хв ' + secs + ' сек';
}

async function sendChunkWithRetry(url, headers, form, onRetry) {
    let lastError = null;

    for (let attempt = 1; attempt <= MAX_RETRIES; attempt++) {
        let response;
        try {
            response = await fetch(url, {
                method: 'POST',
                headers: headers,
                body: form
            });
        } catch (networkError) {
            lastError = networkError;
            if (attempt === MAX_RETRIES) {
                break;
            }
            if (typeof onRetry === 'function') {
                onRetry(attempt, MAX_RETRIES);
            }
            await sleep(RETRY_DELAY_MS * attempt);
            continue;
        }

        if (response.redirected) {
            throw new Error('Сесія користувача закінчилася. Оновіть сторінку та увійдіть знову.');
        }

        if (response.ok) {
            return response;
        }

        let errorText = '';
        try {
            errorText = await response.text();
        } catch (_) {
            errorText = '';
        }

        const httpError = new Error(
            'HTTP ' + response.status + (errorText ? ': ' + errorText : '')
        );

        if (response.status >= 400 && response.status < 500) {
            throw httpError;
        }

        lastError = httpError;
        if (attempt === MAX_RETRIES) {
            break;
        }

        if (typeof onRetry === 'function') {
            onRetry(attempt, MAX_RETRIES);
        }
        await sleep(RETRY_DELAY_MS * attempt);
    }

    throw lastError;
}
document.addEventListener('DOMContentLoaded', function () {
    const input = document.getElementById('videoFiles');
    const button = document.getElementById('uploadButton');
    const progress = document.getElementById('uploadProgress');
    const bar = document.getElementById('uploadBar');
    const status = document.getElementById('uploadStatus');
    const workAreaSelect = document.getElementById('workAreaId');

    if (!input || !button || !progress || !bar || !status) {
        console.error('Не знайдено елементів інтерфейсу для завантаження відео:', {
            input,
            button,
            progress,
            bar,
            status
        });
        return;
    }

    let isUploading = false;

    window.addEventListener('beforeunload', function (event) {
        if (isUploading) {
            event.preventDefault();
        }
    });

    function setControlsDisabled(disabled) {
        button.disabled = disabled;
        input.disabled = disabled;
        if (workAreaSelect) {
            workAreaSelect.disabled = disabled;
        }
    }

    button.addEventListener('click', async function () {
        const recordId = getRecordId(button);
        if (!recordId) {
            status.textContent = 'Помилка: не вдалося визначити ID запису.';
            console.error('Не вдалося визначити recordId з URL:', window.location.pathname);
            return;
        }

        if (!input.files || input.files.length === 0) {
            status.textContent = 'Оберіть хоча б один відеофайл.';
            return;
        }

        const files = Array.from(input.files);

        const emptyFile = files.find(function (file) {
            return file.size === 0;
        });
        if (emptyFile) {
            status.textContent = 'Помилка: файл "' + emptyFile.name + '" порожній (0 байт).';
            return;
        }

        let workAreaId = null;
        if (workAreaSelect) {
            workAreaId = workAreaSelect.value;
            if (!workAreaId) {
                status.textContent = 'Оберіть робочу зону перед завантаженням.';
                workAreaSelect.focus();
                return;
            }
        }

        const csrfTokenElement = document.querySelector('meta[name="_csrf"]');
        const csrfHeaderElement = document.querySelector('meta[name="_csrf_header"]');
        const csrfToken = csrfTokenElement ? csrfTokenElement.content : null;
        const csrfHeader = csrfHeaderElement ? csrfHeaderElement.content : null;

        const headers = {};
        if (csrfToken && csrfHeader) {
            headers[csrfHeader] = csrfToken;
        }

        const totalBytesAllFiles = files.reduce(function (sum, file) {
            return sum + file.size;
        }, 0);
        let uploadedBytesAllFiles = 0;
        const uploadStartTime = performance.now();

        isUploading = true;
        setControlsDisabled(true);
        progress.hidden = false;
        bar.value = 0;
        status.textContent = 'Починаємо завантаження...';

        try {
            const url = '/records/' + recordId + '/videos/chunk';

            for (let fileIndex = 0; fileIndex < files.length; fileIndex++) {
                const file = files[fileIndex];
                const uploadId = createUploadId();
                const totalChunks = Math.ceil(file.size / CHUNK_SIZE);

                for (let chunkNumber = 0; chunkNumber < totalChunks; chunkNumber++) {
                    const start = chunkNumber * CHUNK_SIZE;
                    const end = Math.min(start + CHUNK_SIZE, file.size);
                    const chunk = file.slice(start, end);

                    const form = new FormData();
                    form.append('uploadId', uploadId);
                    form.append('fileName', file.name);
                    form.append('totalSize', String(file.size));
                    form.append('chunkNumber', String(chunkNumber));
                    form.append('totalChunks', String(totalChunks));

                    if (workAreaId) {
                        form.append('workAreaId', workAreaId);
                    }

                    form.append('chunk', chunk, file.name + '.part');

                    await sendChunkWithRetry(url, headers, form, function (attempt, maxRetries) {
                        status.textContent =
                            'Збій мережі. Повторна спроба (' + attempt + '/' + maxRetries + ') ' +
                            'для файлу ' + file.name + ' (частина ' + (chunkNumber + 1) + '/' + totalChunks + ')...';
                    });

                    uploadedBytesAllFiles += chunk.size;

                    const elapsedSeconds = (performance.now() - uploadStartTime) / 1000;
                    const bytesPerSecond = elapsedSeconds > 0
                        ? uploadedBytesAllFiles / elapsedSeconds
                        : 0;
                    const remainingBytes = totalBytesAllFiles - uploadedBytesAllFiles;
                    const remainingSeconds = bytesPerSecond > 0
                        ? remainingBytes / bytesPerSecond
                        : Infinity;

                    const totalPercent = Math.min(
                        100,
                        Math.round((uploadedBytesAllFiles / totalBytesAllFiles) * 100)
                    );
                    const filePercent = Math.round((end / file.size) * 100);

                    bar.value = totalPercent;
                    status.textContent =
                        'Загальний прогрес: ' + totalPercent + '% (' + formatSpeed(bytesPerSecond) + ', ' +
                        'залишилось: ' + formatRemainingTime(remainingSeconds) + ') — ' +
                        'файл ' + (fileIndex + 1) + ' з ' + files.length + ': ' + file.name + ' (' + filePercent + '%)';
                }
            }

            isUploading = false;
            bar.value = 100;
            status.textContent = 'Усі файли успішно завантажено на відеодиск.';

            setTimeout(function () {
                location.reload();
            }, 1500);

        } catch (error) {
            isUploading = false;
            console.error('Помилка завантаження:', error);
            status.textContent = 'Помилка завантаження: ' + error.message;
            setControlsDisabled(false);
        }
    });
});
