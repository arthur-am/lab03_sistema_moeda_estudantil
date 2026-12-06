package br.pucminas.student_coin.controller;

import br.pucminas.student_coin.model.*;
import br.pucminas.student_coin.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.MediaType;

@ExtendWith(MockitoExtension.class)
class LoginControllerTest {
    @Mock AlunoRepository alunos;
    @Mock ProfessorRepository professores;
    @Mock EmpresaParceiraRepository empresas;
    @InjectMocks LoginController controller;
    MockMvc mvc;
    static final String EMAIL = "perfil@example.test";

    @BeforeEach void preparar() { mvc = MockMvcBuilders.standaloneSetup(controller).build(); }

    private void loginValido(String perfil) throws Exception {
        mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + EMAIL + "\",\"senha\":\"teste\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.userType").value(perfil))
            .andExpect(jsonPath("$.userData.id").value(7))
            .andExpect(jsonPath("$.userData.nome").value("Perfil"))
            .andExpect(jsonPath("$.userData.email").value(EMAIL));
    }

    private Aluno aluno() {
        Aluno a = new Aluno(); a.setId(7L); a.setNome("Perfil");
        a.setEmail(EMAIL); a.setSenha("teste"); return a;
    }

    @Test void retornaAlunoSemConsultarOutrosPerfis() throws Exception {
        when(alunos.findByEmail(EMAIL)).thenReturn(Optional.of(aluno()));
        loginValido("ALUNO"); verifyNoInteractions(professores, empresas);
    }
    @Test void retornaProfessor() throws Exception {
        Professor p = new Professor(); p.setId(7L); p.setNome("Perfil");
        p.setEmail(EMAIL); p.setSenha("teste");
        when(professores.findByEmail(EMAIL)).thenReturn(Optional.of(p));
        loginValido("PROFESSOR"); verifyNoInteractions(empresas);
    }
    @Test void retornaEmpresa() throws Exception {
        EmpresaParceira e = new EmpresaParceira(); e.setId(7L); e.setNome("Perfil");
        e.setEmail(EMAIL); e.setSenha("teste");
        when(empresas.findByEmail(EMAIL)).thenReturn(Optional.of(e));
        loginValido("EMPRESA");
    }
    @Test void permiteProfessorQuandoEmailDeAlunoTemOutraSenha() throws Exception {
        Aluno a = aluno(); a.setSenha("outra");
        when(alunos.findByEmail(EMAIL)).thenReturn(Optional.of(a));
        Professor p = new Professor(); p.setId(7L); p.setNome("Perfil");
        p.setEmail(EMAIL); p.setSenha("teste");
        when(professores.findByEmail(EMAIL)).thenReturn(Optional.of(p));
        loginValido("PROFESSOR");
    }
    @Test void rejeitaEmailAusente() throws Exception { loginInvalido(); }
    @Test void rejeitaSenhaIncorreta() throws Exception {
        Aluno a = aluno(); a.setSenha("outra");
        when(alunos.findByEmail(EMAIL)).thenReturn(Optional.of(a)); loginInvalido();
    }
    private void loginInvalido() throws Exception {
        mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + EMAIL + "\",\"senha\":\"teste\"}"))
            .andExpect(status().isUnauthorized()).andExpect(content().string("Credenciais inválidas"));
    }
}
