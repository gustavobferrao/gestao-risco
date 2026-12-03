package br.com.gestaorisco.api.service;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.gestaorisco.api.dto.request.PerguntaSegurancaRequest;
import br.com.gestaorisco.api.dto.request.PerguntasSegurancaRequest;
import br.com.gestaorisco.api.dto.response.PerguntasSegurancaResponse;
import br.com.gestaorisco.api.exception.RecursoNaoEncontradoException;
import br.com.gestaorisco.api.exception.RegraNegocioException;
import br.com.gestaorisco.api.model.PerguntaSeguranca;
import br.com.gestaorisco.api.model.Usuario;
import br.com.gestaorisco.api.repository.PerguntaSegurancaRepository;
import br.com.gestaorisco.api.repository.UsuarioRepository;
import br.com.gestaorisco.api.security.LimiteTentativas;
import lombok.RequiredArgsConstructor;

/**
 * As 3 perguntas de segurança que o próprio usuário escreve para recuperar a senha.
 * A resposta é normalizada (minúsculas, sem acentos, sem pontuação e sem espaços
 * extras) e guardada só em hash BCrypt: "São Paulo." e "sao  paulo" valem igual.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerguntaSegurancaService {

    public static final int QUANTIDADE = 3;
    private static final int RESPOSTA_MINIMA = 3;

    private final PerguntaSegurancaRepository perguntaRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final LimiteTentativas limiteTentativas;

    /** minúsculas, sem acentos, pontuação vira espaço, espaços repetidos viram um só. */
    public static String normalizar(String resposta) {
        if (resposta == null)
            return "";
        String semAcento = Normalizer.normalize(resposta, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return semAcento.toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}]+", " ")
            .trim();
    }

    /** Confere as regras antes de gravar qualquer coisa (o cadastro chama antes de criar o usuário). */
    public void validar(List<PerguntaSegurancaRequest> perguntas) {
        if (perguntas == null || perguntas.size() != QUANTIDADE)
            throw new RegraNegocioException("Cadastre as 3 perguntas de segurança. Elas servem para recuperar a senha.");
        Set<String> textos = new HashSet<>();
        Set<String> respostas = new HashSet<>();
        for (PerguntaSegurancaRequest p : perguntas) {
            if (p == null || p.pergunta() == null || p.pergunta().isBlank())
                throw new RegraNegocioException("Escreva as 3 perguntas de segurança.");
            String resposta = normalizar(p.resposta());
            if (resposta.length() < RESPOSTA_MINIMA)
                throw new RegraNegocioException("Cada resposta precisa ter pelo menos 3 letras ou números.");
            if (!textos.add(normalizar(p.pergunta())))
                throw new RegraNegocioException("As 3 perguntas de segurança precisam ser diferentes.");
            if (!respostas.add(resposta))
                throw new RegraNegocioException("As 3 respostas precisam ser diferentes.");
            if (normalizar(p.pergunta()).contains(resposta))
                throw new RegraNegocioException("A resposta não pode aparecer na própria pergunta.");
        }
    }

    /** Troca as perguntas do usuário pelas novas (já validadas). */
    @Transactional
    public void salvar(Usuario usuario, List<PerguntaSegurancaRequest> perguntas) {
        validar(perguntas);
        perguntaRepository.apagarDoUsuario(usuario.getId());
        for (int i = 0; i < perguntas.size(); i++) {
            PerguntaSeguranca p = new PerguntaSeguranca();
            p.setUsuario(usuario);
            p.setOrdem(i + 1);
            p.setPergunta(perguntas.get(i).pergunta().trim());
            p.setRespostaHash(passwordEncoder.encode(normalizar(perguntas.get(i).resposta())));
            perguntaRepository.save(p);
        }
    }

    /** As perguntas (texto) do usuário, na ordem; vazia se ele não cadastrou. */
    public List<PerguntaSeguranca> doUsuario(Integer usuarioId) {
        return perguntaRepository.findByUsuarioIdOrderByOrdem(usuarioId);
    }

    /**
     * true só se as 3 respostas estiverem certas. Confere todas, mesmo depois de um erro,
     * para o tempo de resposta não indicar qual delas falhou.
     */
    public boolean conferir(List<PerguntaSeguranca> perguntas, List<String> respostas) {
        if (perguntas.size() != QUANTIDADE || respostas == null || respostas.size() != QUANTIDADE)
            return false;
        boolean todasCertas = true;
        for (int i = 0; i < QUANTIDADE; i++)
            todasCertas &= passwordEncoder.matches(normalizar(respostas.get(i)), perguntas.get(i).getRespostaHash());
        return todasCertas;
    }

    // ===================== usuário logado (Preferências) =====================

    public PerguntasSegurancaResponse situacao(Integer usuarioId) {
        Usuario usuario = buscar(usuarioId);
        if (usuario.getSenhaHash() == null)
            return new PerguntasSegurancaResponse(false, false, List.of());
        List<String> textos = doUsuario(usuarioId).stream().map(PerguntaSeguranca::getPergunta).toList();
        return new PerguntasSegurancaResponse(true, textos.size() == QUANTIDADE, textos);
    }

    /** Cadastra ou troca as perguntas. Pede a senha atual: quem pegou o celular desbloqueado não troca sozinho. */
    @Transactional
    public PerguntasSegurancaResponse atualizar(Integer usuarioId, PerguntasSegurancaRequest req) {
        Usuario usuario = buscar(usuarioId);
        if (usuario.getSenhaHash() == null)
            throw new RegraNegocioException("Contas que entram pelo Google recuperam o acesso pelo próprio Google.");
        String chave = String.valueOf(usuarioId);
        limiteTentativas.exigirLiberado("senha-atual", chave);
        if (!passwordEncoder.matches(req.senhaAtual(), usuario.getSenhaHash())) {
            limiteTentativas.registrarFalha("senha-atual", chave);
            // 422 e não 401: 401 faria o app encerrar a sessão
            throw new RegraNegocioException("Senha atual incorreta.");
        }
        limiteTentativas.limpar("senha-atual", chave);
        salvar(usuario, req.perguntas());
        List<String> textos = req.perguntas().stream().map(p -> p.pergunta().trim()).toList();
        return new PerguntasSegurancaResponse(true, true, textos);
    }

    private Usuario buscar(Integer usuarioId) {
        return usuarioRepository.findById(usuarioId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado"));
    }
}
