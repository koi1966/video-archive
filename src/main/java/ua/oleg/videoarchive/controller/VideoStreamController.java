package ua.oleg.videoarchive.controller;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import ua.oleg.videoarchive.model.VideoFile;
import ua.oleg.videoarchive.service.VideoRecordService;
import ua.oleg.videoarchive.service.VideoStorageService;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/stream")
public class VideoStreamController {

    private static final Pattern RANGE =
            Pattern.compile("bytes=(\\d*)-(\\d*)");

    private final VideoRecordService records;
    private final VideoStorageService storage;

    public VideoStreamController(
            VideoRecordService records,
            VideoStorageService storage) {
        this.records = records;
        this.storage = storage;
    }

    /**
     * РџРµСЂРµРґР°С‘С‚ РІРёРґРµРѕ Р±СЂР°СѓР·РµСЂСѓ СЃ РїРѕРґРґРµСЂР¶РєРѕР№ HTTP Range.
     */
    @GetMapping("/{recordId}/{videoId}")
    public ResponseEntity<InputStreamResource> stream(
            @PathVariable String recordId,
            @PathVariable String videoId,
            @RequestHeader(value = "Range", required = false)
            String range,
            Authentication authentication) throws IOException {

        VideoFile video = records.findVideoForUser(recordId, videoId, authentication);
        if (video == null) {
            return ResponseEntity.notFound().build();
        }

        Path path = storage.resolve(video);

        if (!Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }

        long total = Files.size(path);

        // РћРїСЂРµРґРµР»СЏРµРј С‚РёРї РїРѕ СЂР°СЃС€РёСЂРµРЅРёСЋ С„Р°Р№Р»Р°.
        String originalName = video.getOriginalName();
        String lowerName = originalName == null
                ? ""
                : originalName.toLowerCase(java.util.Locale.ROOT);

        MediaType type;

        if (lowerName.endsWith(".mov")
                || lowerName.endsWith(".mp4")
                || lowerName.endsWith(".m4v")) {
            type = MediaType.parseMediaType("video/mp4");
        } else {
            type = MediaTypeFactory.getMediaType(
                            originalName == null ? "" : originalName)
                    .orElse(MediaType.APPLICATION_OCTET_STREAM);
        }

        // РџСЂРѕСЃРёРј Р±СЂР°СѓР·РµСЂ РѕС‚РѕР±СЂР°Р¶Р°С‚СЊ С„Р°Р№Р», Р° РЅРµ СЃРєР°С‡РёРІР°С‚СЊ РµРіРѕ.
        ContentDisposition disposition = ContentDisposition
                .inline()
                .filename(originalName == null ? "video" : originalName)
                .build();

        if (range == null || range.isBlank()) {
            return ResponseEntity.ok()
                    .contentType(type)
                    .contentLength(total)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            disposition.toString())
                    .body(new InputStreamResource(
                            Files.newInputStream(path)));
        }

        Matcher matcher = RANGE.matcher(range.trim());

        if (!matcher.matches() || total == 0) {
            return unsatisfiable(total);
        }

        long start;
        long end;

        try {
            if (matcher.group(1).isEmpty()) {
                // Р—Р°РїСЂРѕСЃ РїРѕСЃР»РµРґРЅРёС… N Р±Р°Р№С‚РѕРІ.
                long suffix = Long.parseLong(matcher.group(2));

                if (suffix <= 0) {
                    return unsatisfiable(total);
                }

                start = Math.max(0, total - suffix);
                end = total - 1;
            } else {
                start = Long.parseLong(matcher.group(1));
                end = matcher.group(2).isEmpty()
                        ? total - 1
                        : Long.parseLong(matcher.group(2));

                if (start < 0 || start >= total || end < start) {
                    return unsatisfiable(total);
                }

                end = Math.min(end, total - 1);
            }
        } catch (NumberFormatException e) {
            return unsatisfiable(total);
        }

        long length = end - start + 1;

        InputStream input = Files.newInputStream(path);

        try {
            skipFully(input, start);
        } catch (IOException e) {
            input.close();
            throw e;
        }

        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(type)
                .contentLength(length)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_RANGE,
                        "bytes " + start + "-" + end + "/" + total)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.toString())
                .body(new InputStreamResource(
                        new BoundedInputStream(input, length)));
    }

    /**
     * Р’РѕР·РІСЂР°С‰Р°РµС‚ HTTP 416, РµСЃР»Рё РґРёР°РїР°Р·РѕРЅ Р±Р°Р№С‚РѕРІ РЅРµРєРѕСЂСЂРµРєС‚РµРЅ.
     */
    private ResponseEntity<InputStreamResource> unsatisfiable(
            long total) {
        return ResponseEntity
                .status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                .header(HttpHeaders.CONTENT_RANGE, "bytes */" + total)
                .build();
    }

    /**
     * РџРѕР»РЅРѕСЃС‚СЊСЋ РїСЂРѕРїСѓСЃРєР°РµС‚ СѓРєР°Р·Р°РЅРЅРѕРµ РєРѕР»РёС‡РµСЃС‚РІРѕ Р±Р°Р№С‚РѕРІ.
     */
    private void skipFully(InputStream input, long count)
            throws IOException {
        long remaining = count;

        while (remaining > 0) {
            long skipped = input.skip(remaining);

            if (skipped > 0) {
                remaining -= skipped;
            } else if (input.read() == -1) {
                throw new IOException("Cannot seek to requested byte");
            } else {
                remaining--;
            }
        }
    }

    /**
     * РћРіСЂР°РЅРёС‡РёРІР°РµС‚ РїРѕС‚РѕРє СЂР°Р·РјРµСЂРѕРј Р·Р°РїСЂРѕС€РµРЅРЅРѕРіРѕ РґРёР°РїР°Р·РѕРЅР°.
     */
    private static class BoundedInputStream extends InputStream {

        private final InputStream delegate;
        private long remaining;

        BoundedInputStream(InputStream delegate, long remaining) {
            this.delegate = delegate;
            this.remaining = remaining;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }

            int value = delegate.read();

            if (value != -1) {
                remaining--;
            }

            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length)
                throws IOException {
            if (remaining <= 0) {
                return -1;
            }

            int maxLength = (int) Math.min(length, remaining);
            int count = delegate.read(buffer, offset, maxLength);

            if (count > 0) {
                remaining -= count;
            }

            return count;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
