package br.com.projeto.processadorvideos.controller;

import br.com.projeto.processadorvideos.service.VideoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/videos")
@CrossOrigin(origins = "*")
public class VideoController {

    private final VideoService videoService;

    public VideoController(VideoService videoService) {
        this.videoService = videoService;
    }

    @PostMapping("/upload")
    public ResponseEntity<?> uploadVideo(@RequestParam("file") MultipartFile file) {
        try {
            Map<String, Object> criado = videoService.enviarVideoOriginal(file);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                    "mensagem", "Vídeo enviado com sucesso para o S3 e registrado no banco!",
                    "id", criado.get("id"),
                    "nomeArquivo", criado.get("nomeArquivo"),
                    "chaveS3", criado.get("chaveS3"),
                    "status", criado.get("status")
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("erro", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", "Falha ao processar o arquivo: " + e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<List> listarVideos() {
        return ResponseEntity.ok(videoService.listarTodos());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(videoService.buscarPorId(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", e.getMessage()));
        }
    }

    @GetMapping("/{id}/original")
    public ResponseEntity<?> buscarOriginalPorId(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(videoService.buscarPartePorId(id, "original"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", e.getMessage()));
        }
    }

    @GetMapping("/{id}/comprimido")
    public ResponseEntity<?> buscarComprimidoPorId(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(videoService.buscarPartePorId(id, "comprimido"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", e.getMessage()));
        }
    }

    @GetMapping("/originais")
    public ResponseEntity<List> listarOriginais() {
        return ResponseEntity.ok(videoService.listarOriginais());
    }

    @GetMapping("/comprimidos")
    public ResponseEntity<List> listarComprimidos() {
        return ResponseEntity.ok(videoService.listarComprimidos());
    }

    @GetMapping("/status")
    public ResponseEntity<?> consultarStatus(@RequestParam("chave") String chave) {
        try {
            return ResponseEntity.ok(videoService.verificarStatusProcessamento(chave));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", e.getMessage()));
        }
    }

    @GetMapping("/download-url")
    public ResponseEntity<?> obterUrlDownload(
            @RequestParam("chave") String chave,
            @RequestParam(defaultValue = "15") int minutos) {
        try {
            String url = videoService.gerarUrlDownload(chave, minutos);
            return ResponseEntity.ok(Map.of(
                    "chaveS3", chave,
                    "urlDownload", url,
                    "expiraEmMinutos", Math.max(1, minutos)
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("erro", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> excluirPorId(@PathVariable Long id) {
        try {
            videoService.excluirPorId(id);
            return ResponseEntity.ok(Map.of(
                    "mensagem", "Vídeo removido do S3 e do banco com sucesso.",
                    "id", id
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", e.getMessage()));
        }
    }

    @DeleteMapping
    public ResponseEntity<?> excluirVideo(@RequestParam("chave") String chave) {
        try {
            videoService.excluirObjeto(chave);
            return ResponseEntity.ok(Map.of(
                    "mensagem", "Objeto removido com sucesso.",
                    "chaveS3", chave
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("erro", e.getMessage()));
        }
    }
}