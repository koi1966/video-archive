package ua.oleg.videoarchive.controller;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import ua.oleg.videoarchive.model.AppUser;
import ua.oleg.videoarchive.model.VideoFile;
import ua.oleg.videoarchive.model.VideoRecord;
import ua.oleg.videoarchive.model.WorkArea;
import ua.oleg.videoarchive.repository.AppUserRepository;
import ua.oleg.videoarchive.repository.WorkAreaRepository;
import ua.oleg.videoarchive.service.ChunkUploadService;
import ua.oleg.videoarchive.service.VideoRecordService;
import ua.oleg.videoarchive.service.VideoStorageService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

@Controller
@RequestMapping("/records")
public class VideoRecordController {
    private final VideoRecordService service;
    private final VideoStorageService storage;
    private final ChunkUploadService chunkUploadService;
    private final AppUserRepository users;
    private final WorkAreaRepository workAreas;

    /**
     * РЎС‚РІРѕСЂСЋС” РєРѕРЅС‚СЂРѕР»РµСЂ РІС–РґРµРѕР°СЂС…С–РІСѓ С– РѕС‚СЂРёРјСѓС” СЃРµСЂРІС–СЃ СЂРѕР±РѕС‚Рё Р· Р·Р°РїРёСЃСЏРјРё, СЃРµСЂРІС–СЃ С„С–Р·РёС‡РЅРѕРіРѕ Р·Р±РµСЂС–РіР°РЅРЅСЏ С– СЃРµСЂРІС–СЃ chunk-Р·Р°РІР°РЅС‚Р°Р¶РµРЅРЅСЏ.
     * @param service РїР°СЂР°РјРµС‚СЂ РјРµС‚РѕРґСѓ
     * @param storage РїР°СЂР°РјРµС‚СЂ РјРµС‚РѕРґСѓ
     * @param chunkUploadService РїР°СЂР°РјРµС‚СЂ РјРµС‚РѕРґСѓ
     * @param users РїР°СЂР°РјРµС‚СЂ РјРµС‚РѕРґСѓ
     * @param workAreas РїР°СЂР°РјРµС‚СЂ РјРµС‚РѕРґСѓ
     */
    public VideoRecordController(VideoRecordService service,
                                 VideoStorageService storage,
                                 ChunkUploadService chunkUploadService,
                                 AppUserRepository users,
                                 WorkAreaRepository workAreas) {
        this.service = service;
        this.storage = storage;
        this.chunkUploadService = chunkUploadService;
        this.users = users;
        this.workAreas = workAreas;
    }

    /**
     * РћР±СЂР°Р±Р°С‚С‹РІР°РµС‚ РїРѕРёСЃРє Р·Р°РїРёСЃРµР№ Р·Р° РІС–РґРїСЂР°РІРЅРёРєРѕРј С„Р°Р№Р»С–РІ, РЅР°Р·РІРѕСЋ С„С–СЂРјРё, Р·Р°РіРѕР»РѕРІРєСѓ С– РґР°С‚РѕСЋ. Р РµР·СѓР»СЊС‚Р°С‚С‹ С– РІРІРµРґС‘РЅРЅС‹Рµ С„РёР»СЊС‚СЂС‹ РїРµСЂРµРґР°СЋС‚СЃСЏ Сѓ С€Р°Р±Р»РѕРЅ `records`.
     * @param provider С„С–Р»СЊС‚СЂ Р·Р° РІС–РґРїСЂР°РІРЅРёРєРѕРј С„Р°Р№Р»С–РІ
     * @param company С„С–Р»СЊС‚СЂ Р·Р° РЅР°Р·РІРѕСЋ С„С–СЂРјРё
     * @param title С„С–Р»СЊС‚СЂ Р·Р° РЅР°Р·РІРѕСЋ Р·Р°РїРёСЃСѓ
     * @param date С„С–Р»СЊС‚СЂ Р·Р° РґР°С‚РѕСЋ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @param model Model РґР»СЏ РїРµСЂРµРґР°С‡Рё РґР°РЅРёС… Сѓ Thymeleaf-С€Р°Р±Р»РѕРЅ
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     */
    @GetMapping
    public String records(
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) LocalDate date,
            Authentication authentication,
            Model model) {
        model.addAttribute("records", service.search(provider, company, title, date, authentication));
        model.addAttribute("provider", provider);
        model.addAttribute("company", company);
        model.addAttribute("title", title);
        model.addAttribute("date", date);
        return "records";
    }

    /**
     * Р’РёРєРѕРЅСѓС” РѕРїРµСЂР°С†С–СЋ `GetMapping` Сѓ СЂР°РјРєР°С… РєР»Р°СЃСѓ `VideoRecordController`.
     * @param model Model РґР»СЏ РїРµСЂРµРґР°С‡Рё РґР°РЅРёС… Сѓ Thymeleaf-С€Р°Р±Р»РѕРЅ
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (@)
     */
    @GetMapping("/new")
    public String newRecord(Model model) {
        VideoRecord record = new VideoRecord();
        record.setRecordDate(LocalDate.now());
        model.addAttribute("record", record);
        return "record-form";
    }

    /**
     * РџСЂРёРЅРёРјР°РµС‚ Р·Р°РїРѕР»РЅРµРЅРЅСѓСЋ VideoRecord С–Р· HTML-С„РѕСЂРјС‹ С– Р·Р±РµСЂС–РіР°С” РµС‘ С‡РµСЂРµР· VideoRecordService, РїСЂРёРІ'СЏР·СѓСЋС‡Рё РїРѕС‚РѕС‡РЅРѕРіРѕ РєРѕСЂРёСЃС‚СѓРІР°С‡Р°.
     * @param record РѕР±вЂ™С”РєС‚ VideoRecord РґР»СЏ СЃРѕС…СЂР°РЅРµРЅРёСЏ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     */
    @PostMapping
    public String save(@ModelAttribute VideoRecord record, Authentication authentication) {
        record.setOwnerUsername(authentication.getName());
        service.save(record);
        return "redirect:/records";
    }

    /**
     * Р—РЅР°С…РѕРґРёС‚СЊ СЃСѓС‰РµСЃС‚РІСѓСЋС‰СѓСЋ Р·Р°РїРёСЃ Р·Р° ID С– РѕС‚РєСЂС‹РІР°РµС‚ С‚Сѓ Р¶Рµ С„РѕСЂРјСѓ Сѓ СЂРµР¶РёРјРµ СЂРµРґР°РєС‚РёСЂРѕРІР°РЅРёСЏ.
     * @param id С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РѕР±вЂ™С”РєС‚Р°
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @param model Model РґР»СЏ РїРµСЂРµРґР°С‡Рё РґР°РЅРёС… Сѓ Thymeleaf-С€Р°Р±Р»РѕРЅ
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     */
    @GetMapping("/{id}/edit")
    public String edit(@PathVariable String id, Authentication authentication, Model model) {
        model.addAttribute("record", service.findForUser(id, authentication));
        return "record-form";
    }

    /**
     * РћР±РЅРѕРІР»СЏРµС‚ Р»РёС€Рµ РїРѕР»СЏ РѕРїРёСЃР°РЅРёСЏ СЃСѓС‰РµСЃС‚РІСѓСЋС‰РµР№ Р·Р°РїРёСЃСѓ С– Р·Р±РµСЂС–РіР°С” РІР¶Рµ РЅР°СЏРІРЅРёР№ СЃРїРёСЃРѕРє РІРёРґРµРѕ, РЅРµ СѓРґР°Р»СЏСЏ СЃРІСЏР·Р°РЅРЅС‹Рµ VideoFile.
     * @param id С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РѕР±вЂ™С”РєС‚Р°
     * @param form С„РѕСЂРјР° Р· Р·РјС–РЅРµРЅРёРјРё РґР°РЅРёРјРё Р·Р°РїРёСЃСѓ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     */
    @PostMapping("/{id}/edit")
    public String update(@PathVariable String id, @ModelAttribute VideoRecord form, Authentication authentication) {
        VideoRecord existing = service.findForUser(id, authentication);

        existing.setFileProvider(form.getFileProvider());
        existing.setRecordDate(form.getRecordDate());
        existing.setCompanyName(form.getCompanyName());
        existing.setTitle(form.getTitle());
        existing.setDescription(form.getDescription());

        // Existing videos and ownerUsername are intentionally preserved.
        service.save(existing);
        return "redirect:/records/" + id;
    }

    /**
     * Р’С–РґРєСЂРёРІР°С” РєР°СЂС‚РєСѓ РєРѕРЅРєСЂРµС‚РЅРѕР№ Р·Р°РїРёСЃСѓ С– РїРµСЂРµРґР°С” С€Р°Р±Р»РѕРЅСѓ РґР°РЅС– Р·Р°РїРёСЃСѓ С–, РїС–Рґ С‡Р°СЃ РїРѕС‚СЂРµР±Рё, СЃРїРёСЃРѕРє СЂРѕР±РѕС‡РёС… Р·РѕРЅ РґР»СЏ Р°РґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂР°.
     * @param id С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РѕР±вЂ™С”РєС‚Р°
     * @param model Model РґР»СЏ РїРµСЂРµРґР°С‡Рё РґР°РЅРёС… Сѓ Thymeleaf-С€Р°Р±Р»РѕРЅ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     */
    @GetMapping("/{id}")
    public String details(@PathVariable String id, Model model, Authentication authentication) {
        model.addAttribute("record", service.findForUser(id, authentication));
        if (isAdmin(authentication)) {
            model.addAttribute("workAreas", workAreas.findAll());
        }
        return "record-details";
    }

    /**
     * РџСЂРёРЅРёРјР°РµС‚ РѕРґРёРЅ 8-РњР‘ chunk РІРµР»РёРєРѕРіРѕ РІС–РґРµРѕС„Р°Р№Р»Сѓ, РѕРїСЂРµРґРµР»СЏРµС‚ СЂРѕР±РѕС‡Сѓ Р·РѕРЅСѓ РїРѕС‚РѕС‡РЅРѕРіРѕ РєРѕСЂРёСЃС‚СѓРІР°С‡Р° С– РїРµСЂРµРґР°С” chunk Сѓ ChunkUploadService. РџРѕРІРµСЂС‚Р°С” JSON Р· РЅРѕРјРµСЂРѕРј С‡Р°СЃС‚РёРЅРё, РѕР±С‰РёРј РєРѕР»РёС‡РµСЃС‚РІРѕРј С‡Р°СЃС‚РёРЅ С– РїСЂРёР·РЅР°РєРѕРј Р·Р°РІРµСЂС€РµРЅРёСЏ.
     * @param id С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РѕР±вЂ™С”РєС‚Р°
     * @param uploadId СѓРЅС–РєР°Р»СЊРЅРёР№ С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РїРѕС‚РѕС‡РЅРѕС— chunk-Р·Р°РІР°РЅС‚Р°Р¶РµРЅРЅСЏ
     * @param fileName РёСЃС…РѕРґРЅРѕРµ С–РјвЂ™СЏ Р·Р°РіСЂСѓР¶Р°РµРјРѕРіРѕ С„Р°Р№Р»Сѓ
     * @param totalSize РїРѕРІРЅРёР№ СЂРѕР·РјС–СЂ РІРёС…С–РґРЅРѕРіРѕ С„Р°Р№Р»Сѓ Сѓ Р±Р°Р№С‚Р°С…
     * @param chunkNumber РЅРѕРјРµСЂ РїРѕС‚РѕС‡РЅРѕС— С‡Р°СЃС‚РёРЅРё, РїРѕС‡РёРЅР°СЋС‡Рё Р· РЅСѓР»СЏ
     * @param totalChunks Р·Р°РіР°Р»СЊРЅР° РєС–Р»СЊРєС–СЃС‚СЊ С‡Р°СЃС‚РёРЅ
     * @param chunk РїРѕС‚РѕС‡РЅР° С‡Р°СЃС‚РёРЅР° РІРµР»РёРєРѕРіРѕ С„Р°Р№Р»Сѓ
     * @param workAreaId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ СЂРѕР±РѕС‡РѕС— Р·РѕРЅРё РєРѕСЂРёСЃС‚СѓРІР°С‡Р°
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (Object>)
     * @throws IOException СЏРєС‰Рѕ РѕРїРµСЂР°С†С–СЏ РІРІРµРґРµРЅРЅСЏ-РІРёРІРµРґРµРЅРЅСЏ РЅРµ РјРѕР¶Рµ Р±С‹С‚СЊ РІС‹РїРѕР»РЅРµРЅР°
     */
    @PostMapping("/{id}/videos/chunk")
    @ResponseBody
    public Map<String, Object> uploadChunk(
            @PathVariable String id,
            @RequestParam String uploadId,
            @RequestParam String fileName,
            @RequestParam long totalSize,
            @RequestParam int chunkNumber,
            @RequestParam int totalChunks,
            @RequestParam("chunk") MultipartFile chunk,
            @RequestParam(required = false) String workAreaId,
            Authentication authentication) throws IOException {

        service.findForUser(id, authentication);

        WorkArea workArea = resolveUploadWorkArea(authentication, workAreaId);

        boolean completed = chunkUploadService.writeChunk(
                id, uploadId, fileName, totalSize, chunkNumber, totalChunks, chunk, workArea);

        return Map.of(
                "completed", completed,
                "chunkNumber", chunkNumber,
                "totalChunks", totalChunks);
    }

    /**
     * РџСЂРёРЅРёРјР°РµС‚ РѕРґРёРЅ Р°Р±Рѕ РЅРµСЃРєРѕР»СЊРєРѕ РѕР±С‹С‡РЅС‹С… MultipartFile, РѕРїСЂРµРґРµР»СЏРµС‚ СЂРѕР±РѕС‡Сѓ Р·РѕРЅСѓ С– РїРµСЂРµРґР°С” С„Р°Р№Р»С‹ Сѓ VideoRecordService РґР»СЏ С„С–Р·РёС‡РЅРѕРіРѕ СЃРѕС…СЂР°РЅРµРЅРёСЏ С– РґРѕР±Р°РІР»РµРЅРёСЏ РјРµС‚Р°РґР°РЅРЅС‹С… Сѓ Р·Р°РїРёСЃ.
     * @param id С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ РѕР±вЂ™С”РєС‚Р°
     * @param files РјР°СЃРёРІ Р·Р°РІР°РЅС‚Р°Р¶СѓРІР°РЅРёС… РІС–РґРµРѕС„Р°Р№Р»С–РІ
     * @param workAreaId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ СЂРѕР±РѕС‡РѕС— Р·РѕРЅРё РєРѕСЂРёСЃС‚СѓРІР°С‡Р°
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (String)
     * @throws IOException СЏРєС‰Рѕ РѕРїРµСЂР°С†С–СЏ РІРІРµРґРµРЅРЅСЏ-РІРёРІРµРґРµРЅРЅСЏ РЅРµ РјРѕР¶Рµ Р±С‹С‚СЊ РІС‹РїРѕР»РЅРµРЅР°
     */
    @PostMapping("/{id}/videos")
    public String upload(@PathVariable String id,
                         @RequestParam("files") MultipartFile[] files,
                         @RequestParam(required = false) String workAreaId,
                         Authentication authentication) throws IOException {
        WorkArea workArea = resolveUploadWorkArea(authentication, workAreaId);
        service.addVideos(id, files, workArea, authentication);
        return "redirect:/records/" + id;
    }

    /**
     * Р—РЅР°С…РѕРґРёС‚СЊ VideoFile, РІРёР·РЅР°С‡Р°С” Р№РѕРіРѕ С„С–Р·РёС‡РЅРёР№ С€Р»СЏС… С– РїРµСЂРµРґР°С” С„Р°Р№Р» Р±СЂР°СѓР·РµСЂСѓ СЏРє РІРєР»Р°РґРµРЅРЅСЏ РґР»СЏ Р·Р°РІР°РЅС‚Р°Р¶РµРЅРЅСЏ Р· РёСЃС…РѕРґРЅС‹Рј РёРјРµРЅРµРј С„Р°Р№Р»Сѓ.
     * @param recordId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ Р·Р°РїРёСЃСѓ VideoRecord
     * @param videoId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ VideoFile РІСЃРµСЂРµРґРёРЅС– Р·Р°РїРёСЃСѓ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (ResponseEntity<InputStreamResource>)
     * @throws IOException СЏРєС‰Рѕ РѕРїРµСЂР°С†С–СЏ РІРІРµРґРµРЅРЅСЏ-РІРёРІРµРґРµРЅРЅСЏ РЅРµ РјРѕР¶Рµ Р±С‹С‚СЊ РІС‹РїРѕР»РЅРµРЅР°
     */
    @GetMapping("/{recordId}/videos/{videoId}/download")
    public ResponseEntity<InputStreamResource> download(
            @PathVariable String recordId,
            @PathVariable String videoId,
            Authentication authentication) throws IOException {
        VideoFile video = service.findVideoForUser(recordId, videoId, authentication);
        Path path = storage.resolve(video);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(video.getOriginalName())
                                .build().toString())
                .contentLength(Files.size(path))
                .body(new InputStreamResource(Files.newInputStream(path)));
    }

    /**
     * Р—РЅР°С…РѕРґРёС‚СЊ VideoFile С– РѕС‚РґР°С‘С‚ РµРіРѕ РІРјС–СЃС‚ РґР»СЏ РїРµСЂРµРіР»СЏРґСѓ. Р’РёР·РЅР°С‡Р°С” MIME-С‚РёРї Р·Р° РёСЃС…РѕРґРЅРѕРјСѓ РёРјРµРЅРё С„Р°Р№Р»Сѓ.
     * @param recordId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ Р·Р°РїРёСЃСѓ VideoRecord
     * @param videoId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ VideoFile РІСЃРµСЂРµРґРёРЅС– Р·Р°РїРёСЃСѓ
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (ResponseEntity<InputStreamResource>)
     * @throws IOException СЏРєС‰Рѕ РѕРїРµСЂР°С†С–СЏ РІРІРµРґРµРЅРЅСЏ-РІРёРІРµРґРµРЅРЅСЏ РЅРµ РјРѕР¶Рµ Р±С‹С‚СЊ РІС‹РїРѕР»РЅРµРЅР°
     */
    @GetMapping("/{recordId}/videos/{videoId}/play")
    public ResponseEntity<InputStreamResource> play(
            @PathVariable String recordId,
            @PathVariable String videoId,
            Authentication authentication) throws IOException {
        VideoFile video = service.findVideoForUser(recordId, videoId, authentication);
        Path path = storage.resolve(video);

        MediaType type = MediaTypeFactory.getMediaType(video.getOriginalName())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        return ResponseEntity.ok()
                .contentType(type)
                .contentLength(Files.size(path))
                .body(new InputStreamResource(Files.newInputStream(path)));
    }

    /** РўРѕР»СЊРєРѕ ADMIN: РґРѕРїРѕР»РЅРёС‚РµР»СЊРЅРѕ Р·Р°С‰РёС‰РµРЅРѕ SecurityConfig. */
    @PostMapping("/{recordId}/videos/{videoId}/delete")
    public String deleteVideo(@PathVariable String recordId, @PathVariable String videoId)
            throws IOException {
        service.deleteVideo(recordId, videoId);
        return "redirect:/records/" + recordId;
    }

    /** РўРѕР»СЊРєРѕ ADMIN, РїРѕС‚РѕРјСѓ С‡С‚Рѕ РІРёРґР°Р»РµРЅРЅСЏ Р·Р°РїРёСЃСѓ С‚Р°РєРѕР¶ РІРёРґР°Р»СЏС” РµРµ С„РёР·РёС‡РµСЃРєРёРµ РІС–РґРµРѕС„Р°Р№Р»Рё. */
    @PostMapping("/{id}/delete")
    public String deleteRecord(@PathVariable String id) throws IOException {
        service.deleteRecord(id);
        return "redirect:/records";
    }

    /**
     * Р’РёР·РЅР°С‡Р°С” СЂРѕР±РѕС‡Сѓ Р·РѕРЅСѓ, Сѓ РєРѕС‚РѕСЂСѓСЋ СЂР°Р·СЂРµС€РµРЅРѕ Р·Р°РїРёСЃС‹РІР°С‚СЊ С„Р°Р№Р». ADMIN РјРѕР¶Рµ РІС‹Р±СЂР°С‚СЊ СЂРѕР±РѕС‡Сѓ Р·РѕРЅСѓ С–Р· С„РѕСЂРјС‹, РѕР±С‹С‡РЅС‹Р№ USER РѕС‚СЂРёРјСѓС” РµС‘ С–Р· СЃРѕР±СЃС‚РІРµРЅРЅРѕРіРѕ РїСЂРѕС„РёР»СЏ. РџРµСЂРµРІС–СЂСЏС” СЃСѓС‰РµСЃС‚РІРѕРІР°РЅРёРµ Р·РѕРЅРё С– РЅР°СЏРІРЅС–СЃС‚СЊ patch.
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @param requestedWorkAreaId С–РґРµРЅС‚РёС„С–РєР°С‚РѕСЂ СЂРѕР±РѕС‡РѕС— Р·РѕРЅРё, РІРёР±СЂР°РЅРѕС— Р°РґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂРѕРј
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (WorkArea)
     */
    private WorkArea resolveUploadWorkArea(Authentication authentication, String requestedWorkAreaId) {
        AppUser user = users.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "РџРѕР»СЊР·РѕРІР°С‚РµР»СЊ РЅРµ РЅР°Р№РґРµРЅ"));

        boolean admin = "ADMIN".equalsIgnoreCase(user.getRole());
        String effectiveId = admin ? requestedWorkAreaId : user.getWorkAreaId();

        if (effectiveId == null || effectiveId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    admin
                            ? "РђРґРјРёРЅРёСЃС‚СЂР°С‚РѕСЂ РґРѕР»Р¶РµРЅ РІС‹Р±СЂР°С‚СЊ СЂР°Р№РѕРЅ СЂР°Р±РѕС‚С‹ РґР»СЏ Р·Р°РіСЂСѓР·РєРё РІРёРґРµРѕ"
                            : "Р”Р»СЏ РїРѕР»СЊР·РѕРІР°С‚РµР»СЏ РЅРµ РЅР°Р·РЅР°С‡РµРЅ СЂР°Р№РѕРЅ СЂР°Р±РѕС‚С‹");
        }

        WorkArea workArea = workAreas.findById(effectiveId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Р Р°Р№РѕРЅ СЂР°Р±РѕС‚С‹ РЅРµ РЅР°Р№РґРµРЅ"));

        if (workArea.getPatch() == null || workArea.getPatch().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Р”Р»СЏ СЂР°Р№РѕРЅР° '" + workArea.getName() + "' РЅРµ Р·Р°РґР°РЅ patch");
        }

        return workArea;
    }

    /**
     * РџРµСЂРµРІС–СЂСЏС” РЅР°СЏРІРЅС–СЃС‚СЊ Сѓ Authentication СЂРѕР»Рё ROLE_ADMIN.
     * @param authentication РґР°РЅС– РїРѕС‚РѕС‡РЅРѕС— Р°РІС‚РµРЅС‚РёС„С–РєР°С†С–С—
     * @return СЂРµР·СѓР»СЊС‚Р°С‚ СЂРѕР±РѕС‚Рё РјРµС‚РѕРґСѓ (boolean)
     */
    private boolean isAdmin(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
