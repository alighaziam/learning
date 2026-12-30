package io.prouzal.app.homework;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio/draft")
@PreAuthorize("hasAnyRole('TEACHER','LEARNER')")
public class LessonStudioDraftBundleController {
    private final LessonStudioDraftController drafts;
    private final LessonStudioDraftMediaController media;
    private final ObjectMapper mapper;
    private final Validator validator;
    public LessonStudioDraftBundleController(LessonStudioDraftController drafts, LessonStudioDraftMediaController media, ObjectMapper mapper, Validator validator) {
        this.drafts=drafts; this.media=media; this.mapper=mapper; this.validator=validator;
    }
    @PutMapping(value="/bundle", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional(rollbackFor=Exception.class)
    public void save(@RequestPart("draft") String json, @RequestPart(value="image",required=false) MultipartFile image,
                     @RequestPart(value="audio",required=false) MultipartFile audio, JwtAuthenticationToken authentication) throws IOException {
        if(json.length()>160000)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        LessonStudioDraftController.Draft draft;
        try { draft=mapper.readValue(json, LessonStudioDraftController.Draft.class); }
        catch(IOException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid draft",exception); }
        if(!validator.validate(draft).isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid draft");
        drafts.save(draft,authentication);
        if(image!=null)media.save("image",image,authentication);
        if(audio!=null)media.save("audio",audio,authentication);
    }
}
