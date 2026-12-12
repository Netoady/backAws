package br.com.projeto.processadorvideos.service;

import br.com.projeto.processadorvideos.model.StatusProcessamento;
import br.com.projeto.processadorvideos.model.Video;
import br.com.projeto.processadorvideos.repository.VideoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class VideoService {

    private static final String PASTA_ORIGINAIS = "videos-originais/";
    private static final String PASTA_COMPRIMIDOS = "videos-comprimidos/";

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final VideoRepository videoRepository;

    @Value("${aws.s3.bucket}")
    private String nomeBucket;

    public VideoService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            VideoRepository videoRepository
    ) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.videoRepository = videoRepository;
    }

    public Map<String, Object> enviarVideoOriginal(MultipartFile arquivo) throws IOException {
        if (arquivo.isEmpty()) {
            throw new IllegalArgumentException("O arquivo de vídeo está vazio.");
        }

        String nomeArquivo = arquivo.getOriginalFilename() != null
                ? arquivo.getOriginalFilename().replaceAll("\\s+", "_")
                : "video.mp4";

        String prefixoUnico = UUID.randomUUID().toString();
        String chaveS3 = PASTA_ORIGINAIS + prefixoUnico + "-" + nomeArquivo;

        PutObjectRequest requisicao = PutObjectRequest.builder()
                .bucket(nomeBucket)
                .key(chaveS3)
                .contentType(arquivo.getContentType())
                .build();

        s3Client.putObject(
                requisicao,
                RequestBody.fromInputStream(arquivo.getInputStream(), arquivo.getSize())
        );

        Video video = new Video();
        video.setNomeArquivo(nomeArquivo);
        video.setChaveOriginalS3(chaveS3);
        video.setTamanhoOriginalBytes(arquivo.getSize());
        video.setStatus(StatusProcessamento.AGUARDANDO_COMPRESSAO);

        Video salvo = videoRepository.save(video);

        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", salvo.getId());
        resposta.put("nomeArquivo", salvo.getNomeArquivo());
        resposta.put("chaveS3", salvo.getChaveOriginalS3());
        resposta.put("status", salvo.getStatus().name());
        return resposta;
    }

    public List<?> listarTodos() {
        return videoRepository.findAllByOrderByIdDesc()
                .stream()
                .map(this::sincronizarEMapearResumo)
                .toList();
    }

    public List<?> listarOriginais() {
        return listarTodos();
    }

    public List<?> listarComprimidos() {
        return videoRepository.findAllByOrderByIdDesc()
                .stream()
                .map(this::sincronizarComS3SeNecessario)
                .filter(v -> v.getChaveComprimidoS3() != null)
                .map(this::mapearResumo)
                .toList();
    }

    public Map<String, Object> buscarPorId(Long id) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vídeo não encontrado com ID: " + id));

        Video atualizado = sincronizarComS3SeNecessario(video);
        return mapearDetalhePorId(atualizado);
    }

    public Map<String, Object> buscarPartePorId(Long id, String tipo) {
        Map<String, Object> detalhe = buscarPorId(id);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", detalhe.get("id"));
        resposta.put("nomeArquivo", detalhe.get("nomeArquivo"));
        resposta.put("status", detalhe.get("status"));

        if ("comprimido".equalsIgnoreCase(tipo)) {
            resposta.put("comprimido", detalhe.get("comprimido"));
        } else {
            resposta.put("original", detalhe.get("original"));
        }
        return resposta;
    }

    public Map<String, Object> verificarStatusProcessamento(String chaveOriginal) {
        if (chaveOriginal == null || chaveOriginal.isBlank()) {
            throw new IllegalArgumentException("Informe a chaveS3 do vídeo original.");
        }

        String chaveLimpa = chaveOriginal.startsWith("/") ? chaveOriginal.substring(1) : chaveOriginal;

        Video video = videoRepository.findByChaveOriginalS3(chaveLimpa)
                .orElseThrow(() -> new IllegalArgumentException("Vídeo não encontrado no banco: " + chaveLimpa));

        Video atualizado = sincronizarComS3SeNecessario(video);
        boolean comprimido = atualizado.getStatus() == StatusProcessamento.COMPRIMIDO;

        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", atualizado.getId());
        resposta.put("chaveOriginal", atualizado.getChaveOriginalS3());
        resposta.put("processado", comprimido);
        resposta.put("status", atualizado.getStatus().name());
        resposta.put(
                "chavesComprimidas",
                atualizado.getChaveComprimidoS3() != null
                        ? List.of(atualizado.getChaveComprimidoS3())
                        : List.of()
        );
        return resposta;
    }

    public String gerarUrlDownload(String chaveS3, int minutosValidade) {
        if (chaveS3 == null || chaveS3.isBlank()) {
            throw new IllegalArgumentException("A chaveS3 é obrigatória para gerar a URL.");
        }

        String chaveLimpa = chaveS3.startsWith("/") ? chaveS3.substring(1) : chaveS3;

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(nomeBucket)
                .key(chaveLimpa)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(Math.max(1, minutosValidade)))
                .getObjectRequest(getObjectRequest)
                .build();

        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }

    public void excluirPorId(Long id) {
        Video video = videoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vídeo não encontrado com ID: " + id));

        if (video.getChaveOriginalS3() != null && !video.getChaveOriginalS3().isBlank()) {
            excluirObjetoS3(video.getChaveOriginalS3());
        }
        if (video.getChaveComprimidoS3() != null && !video.getChaveComprimidoS3().isBlank()) {
            excluirObjetoS3(video.getChaveComprimidoS3());
        }

        videoRepository.delete(video);
    }

    public void excluirObjeto(String chaveS3) {
        if (chaveS3 == null || chaveS3.isBlank()) {
            throw new IllegalArgumentException("A chaveS3 é obrigatória para exclusão.");
        }

        String chaveLimpa = chaveS3.startsWith("/") ? chaveS3.substring(1) : chaveS3;
        excluirObjetoS3(chaveLimpa);

        videoRepository.findByChaveOriginalS3(chaveLimpa).ifPresent(video -> {
            if (video.getChaveComprimidoS3() != null && !video.getChaveComprimidoS3().isBlank()) {
                excluirObjetoS3(video.getChaveComprimidoS3());
            }
            videoRepository.delete(video);
        });
    }

    private void excluirObjetoS3(String chaveLimpa) {
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(nomeBucket)
                .key(chaveLimpa)
                .build());
    }

    private Video sincronizarComS3SeNecessario(Video video) {
        if (video.getChaveComprimidoS3() != null && video.getStatus() == StatusProcessamento.COMPRIMIDO) {
            return video;
        }

        String chaveOriginal = video.getChaveOriginalS3();
        String nomeComPrefixo = chaveOriginal.contains("/")
                ? chaveOriginal.substring(chaveOriginal.lastIndexOf("/") + 1)
                : chaveOriginal;

        Optional<S3Object> comprimidoEncontrado = s3Client.listObjectsV2(
                        ListObjectsV2Request.builder()
                                .bucket(nomeBucket)
                                .prefix(PASTA_COMPRIMIDOS)
                                .build()
                )
                .contents()
                .stream()
                .filter(obj -> !obj.key().endsWith("/") && obj.key().contains(nomeComPrefixo))
                .findFirst();

        if (comprimidoEncontrado.isPresent()) {
            S3Object obj = comprimidoEncontrado.get();
            video.setChaveComprimidoS3(obj.key());
            video.setTamanhoComprimidoBytes(obj.size());
            video.setStatus(StatusProcessamento.COMPRIMIDO);
            return videoRepository.save(video);
        }

        return video;
    }

    private Map<String, Object> sincronizarEMapearResumo(Video video) {
        return mapearResumo(sincronizarComS3SeNecessario(video));
    }

    private Map<String, Object> mapearResumo(Video video) {
        long origBytes = video.getTamanhoOriginalBytes() != null ? video.getTamanhoOriginalBytes() : 0L;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", video.getId());
        item.put("nomeArquivo", video.getNomeArquivo());
        item.put("chaveS3", video.getChaveOriginalS3());
        item.put("chaveComprimidoS3", video.getChaveComprimidoS3());
        item.put("status", video.getStatus().name());
        item.put("tamanhoBytes", origBytes);
        item.put("tamanhoMb", bytesParaMb(origBytes));
        item.put("tamanhoComprimidoBytes", video.getTamanhoComprimidoBytes());
        item.put(
                "tamanhoComprimidoMb",
                video.getTamanhoComprimidoBytes() != null ? bytesParaMb(video.getTamanhoComprimidoBytes()) : null
        );
        item.put("criadoEm", video.getCriadoEm() != null ? video.getCriadoEm().toString() : null);
        return item;
    }

    private Map<String, Object> mapearDetalhePorId(Video video) {
        long origBytes = video.getTamanhoOriginalBytes() != null ? video.getTamanhoOriginalBytes() : 0L;

        Map<String, Object> originalMap = new LinkedHashMap<>();
        originalMap.put("chaveS3", video.getChaveOriginalS3());
        originalMap.put("tamanhoBytes", origBytes);
        originalMap.put("tamanhoMb", bytesParaMb(origBytes));

        Map<String, Object> comprimidoMap = new LinkedHashMap<>();
        boolean temComprimido = video.getChaveComprimidoS3() != null;
        comprimidoMap.put("disponivel", temComprimido);
        comprimidoMap.put("chaveS3", video.getChaveComprimidoS3());
        comprimidoMap.put("tamanhoBytes", video.getTamanhoComprimidoBytes());
        comprimidoMap.put(
                "tamanhoMb",
                video.getTamanhoComprimidoBytes() != null ? bytesParaMb(video.getTamanhoComprimidoBytes()) : null
        );

        Map<String, Object> detalhe = new LinkedHashMap<>();
        detalhe.put("id", video.getId());
        detalhe.put("nomeArquivo", video.getNomeArquivo());
        detalhe.put("status", video.getStatus().name());
        detalhe.put("criadoEm", video.getCriadoEm() != null ? video.getCriadoEm().toString() : null);
        detalhe.put("original", originalMap);
        detalhe.put("comprimido", comprimidoMap);
        return detalhe;
    }

    private double bytesParaMb(long bytes) {
        return Math.round((bytes / (1024.0 * 1024.0)) * 100.0) / 100.0;
    }
}