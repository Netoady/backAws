package br.com.projeto.processadorvideos.repository;

import br.com.projeto.processadorvideos.model.StatusProcessamento;
import br.com.projeto.processadorvideos.model.Video;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VideoRepository extends JpaRepository<Video, Long> {

    Optional<Video> findByChaveOriginalS3(String chaveOriginalS3);

    List<Video> findAllByOrderByIdDesc();

    List<Video> findByStatusOrderByIdDesc(StatusProcessamento status);

    List<Video> findByChaveComprimidoS3IsNotNullOrderByIdDesc();
}