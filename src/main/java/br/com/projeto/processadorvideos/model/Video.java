package br.com.projeto.processadorvideos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "videos")
public class Video {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nome_arquivo", nullable = false)
    private String nomeArquivo;

    @Column(name = "chave_original_s3", nullable = false, unique = true)
    private String chaveOriginalS3;

    @Column(name = "tamanho_original_bytes", nullable = false)
    private Long tamanhoOriginalBytes;

    @Column(name = "chave_comprimido_s3")
    private String chaveComprimidoS3;

    @Column(name = "tamanho_comprimido_bytes")
    private Long tamanhoComprimidoBytes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private StatusProcessamento status;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    public Video() {
    }

    @PrePersist
    protected void aoCriar() {
        if (this.criadoEm == null) {
            this.criadoEm = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = StatusProcessamento.AGUARDANDO_COMPRESSAO;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNomeArquivo() {
        return nomeArquivo;
    }

    public void setNomeArquivo(String nomeArquivo) {
        this.nomeArquivo = nomeArquivo;
    }

    public String getChaveOriginalS3() {
        return chaveOriginalS3;
    }

    public void setChaveOriginalS3(String chaveOriginalS3) {
        this.chaveOriginalS3 = chaveOriginalS3;
    }

    public Long getTamanhoOriginalBytes() {
        return tamanhoOriginalBytes;
    }

    public void setTamanhoOriginalBytes(Long tamanhoOriginalBytes) {
        this.tamanhoOriginalBytes = tamanhoOriginalBytes;
    }

    public String getChaveComprimidoS3() {
        return chaveComprimidoS3;
    }

    public void setChaveComprimidoS3(String chaveComprimidoS3) {
        this.chaveComprimidoS3 = chaveComprimidoS3;
    }

    public Long getTamanhoComprimidoBytes() {
        return tamanhoComprimidoBytes;
    }

    public void setTamanhoComprimidoBytes(Long tamanhoComprimidoBytes) {
        this.tamanhoComprimidoBytes = tamanhoComprimidoBytes;
    }

    public StatusProcessamento getStatus() {
        return status;
    }

    public void setStatus(StatusProcessamento status) {
        this.status = status;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }
}