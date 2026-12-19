package com.torquegestao;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquegestao.domain.Client;
import com.torquegestao.domain.Mechanic;
import com.torquegestao.domain.Role;
import com.torquegestao.domain.ServiceOrderStatus;
import com.torquegestao.domain.User;
import com.torquegestao.domain.Vehicle;
import com.torquegestao.dto.PaymentRequest;
import com.torquegestao.domain.PaymentMethod;
import com.torquegestao.dto.ServiceOrderRequest;
import com.torquegestao.dto.ServiceOrderResponse;
import com.torquegestao.dto.StatusUpdateRequest;
import com.torquegestao.repository.ClientRepository;
import com.torquegestao.repository.MechanicRepository;
import com.torquegestao.repository.UserRepository;
import com.torquegestao.repository.VehicleRepository;
import com.torquegestao.security.AppUserDetails;
import com.torquegestao.service.PaymentService;
import com.torquegestao.service.ServiceOrderService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/** Contas a receber (API e tela), card do dashboard e impressão da OS. */
class ReceivablesAndPrintIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ClientRepository clients;
    @Autowired VehicleRepository vehicles;
    @Autowired MechanicRepository mechanics;
    @Autowired ServiceOrderService orderService;
    @Autowired PaymentService paymentService;

    private AppUserDetails principal(Role role) {
        User u = new User();
        u.setName("Teste " + role);
        u.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@teste.com");
        u.setPasswordHash(encoder.encode("x12345"));
        u.setRole(role);
        u.setActive(true);
        return new AppUserDetails(users.saveAndFlush(u));
    }

    private ServiceOrderResponse osFinalizada(AppUserDetails admin, String labor) {
        Client client = new Client();
        client.setName("Cliente A Receber");
        client = clients.saveAndFlush(client);
        Vehicle vehicle = new Vehicle();
        vehicle.setPlate("R" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        vehicle.setBrand("VW");
        vehicle.setModel("Gol");
        vehicle.setYear(2015);
        vehicle.setClient(client);
        vehicle = vehicles.saveAndFlush(vehicle);
        ServiceOrderResponse order = orderService.create(
                new ServiceOrderRequest(client.getId(), vehicle.getId(), null, "Revisão"), admin.getId());
        orderService.updateLaborAmount(order.id(), new BigDecimal(labor), admin);
        for (ServiceOrderStatus next : new ServiceOrderStatus[] {
                ServiceOrderStatus.EM_DIAGNOSTICO, ServiceOrderStatus.AGUARDANDO_APROVACAO,
                ServiceOrderStatus.APROVADA, ServiceOrderStatus.EM_EXECUCAO, ServiceOrderStatus.FINALIZADA}) {
            orderService.updateStatus(order.id(), new StatusUpdateRequest(next, null), admin);
        }
        return order;
    }

    @Test
    void osComSaldoApareceEmContasAReceberEQuitadaSai() {
        AppUserDetails admin = principal(Role.ADMIN);
        ServiceOrderResponse aberta = osFinalizada(admin, "120.00");
        ServiceOrderResponse quitada = osFinalizada(admin, "80.00");
        paymentService.register(quitada.id(), new PaymentRequest(new BigDecimal("80.00"), PaymentMethod.PIX, null),
                admin.getId());

        // mais recentes primeiro: não depende de quantas OS pendentes os outros testes deixaram no banco
        var page = orderService.receivables(PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "completedAt")));

        assertTrue(page.content().stream().anyMatch(o -> o.id().equals(aberta.id())));
        assertTrue(page.content().stream().noneMatch(o -> o.id().equals(quitada.id())));
        assertTrue(orderService.receivableTotal().compareTo(new BigDecimal("120.00")) >= 0);
    }

    @Test
    void apiDeContasAReceberExigePermissaoFinanceira() throws Exception {
        mvc.perform(get("/api/service-orders/receivables"))
                .andExpect(status().isUnauthorized());
        // a tela web também bloqueia o mecânico
        mvc.perform(get("/service-orders/receivables").with(user(principal(Role.MECHANIC))))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardMostraOCardDeContasAReceber() throws Exception {
        AppUserDetails admin = principal(Role.ADMIN);
        osFinalizada(admin, "55.00");

        mvc.perform(get("/").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("a receber")));
    }

    @Test
    void impressaoDaOsMostraDadosEBotaoDeImprimir() throws Exception {
        AppUserDetails admin = principal(Role.ADMIN);
        ServiceOrderResponse order = osFinalizada(admin, "90.00");

        mvc.perform(get("/service-orders/" + order.id() + "/print").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(order.orderNumber())))
                .andExpect(content().string(containsString("Cliente A Receber")))
                .andExpect(content().string(containsString("data-print")))
                .andExpect(content().string(containsString("/js/print.js")));
    }

    @Test
    void mecanicoNaoImprimeOsDeOutroMecanico() throws Exception {
        AppUserDetails admin = principal(Role.ADMIN);
        AppUserDetails mecanico = principal(Role.MECHANIC);
        Mechanic perfil = new Mechanic();
        perfil.setName("Zé");
        perfil.setUserId(mecanico.getId());
        mechanics.saveAndFlush(perfil);
        // OS sem mecânico atribuído: não pertence a ele
        ServiceOrderResponse order = osFinalizada(admin, "10.00");

        // ForbiddenException de negócio vira redirect com mensagem (WebAdvice), não 403 do Spring Security
        mvc.perform(get("/service-orders/" + order.id() + "/print").with(user(mecanico)))
                .andExpect(status().is3xxRedirection());
    }
}
