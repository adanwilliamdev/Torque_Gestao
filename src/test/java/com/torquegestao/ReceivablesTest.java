package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.torquegestao.domain.Client;
import com.torquegestao.domain.PaymentStatus;
import com.torquegestao.domain.ServiceOrder;
import com.torquegestao.domain.ServiceOrderStatus;
import com.torquegestao.domain.Vehicle;
import com.torquegestao.repository.ServiceOrderRepository;
import com.torquegestao.repository.ServiceOrderStatusHistoryRepository;
import com.torquegestao.repository.UserRepository;
import com.torquegestao.service.ClientService;
import com.torquegestao.service.InventoryService;
import com.torquegestao.service.MechanicService;
import com.torquegestao.service.ServiceOrderService;
import com.torquegestao.service.VehicleService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Contas a receber: OS finalizadas com saldo em aberto. */
@ExtendWith(MockitoExtension.class)
class ReceivablesTest {

    @Mock ServiceOrderRepository orders;
    @Mock ClientService clientService;
    @Mock VehicleService vehicleService;
    @Mock MechanicService mechanicService;
    @Mock InventoryService inventory;
    @Mock ServiceOrderStatusHistoryRepository history;
    @Mock UserRepository users;

    ServiceOrderService service;

    @BeforeEach
    void setUp() {
        service = new ServiceOrderService(
                orders, clientService, vehicleService, mechanicService, inventory, history, users);
    }

    private static ServiceOrder finalizedOrder(String total, String paid) {
        Client client = new Client();
        client.setId(UUID.randomUUID());
        client.setName("Cliente");
        Vehicle vehicle = new Vehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setBrand("Fiat");
        vehicle.setModel("Uno");
        vehicle.setPlate("ABC1D23");
        ServiceOrder o = new ServiceOrder();
        o.setId(UUID.randomUUID());
        o.setOrderNumber("OS2026000001");
        o.setClient(client);
        o.setVehicle(vehicle);
        o.setStatus(ServiceOrderStatus.FINALIZADA);
        o.setTotalAmount(new BigDecimal(total));
        o.setPaidAmount(new BigDecimal(paid));
        o.refreshPaymentStatus();
        return o;
    }

    @Test
    void listaSoFinalizadasNaoQuitadasMaisAntigasPrimeiro() {
        ServiceOrder parcial = finalizedOrder("200.00", "50.00");
        Page<ServiceOrder> page = new PageImpl<>(List.of(parcial));
        when(orders.findByStatusAndPaymentStatusNot(any(), any(), any(Pageable.class))).thenReturn(page);

        var result = service.receivables(PageRequest.of(0, 20));

        assertEquals(1, result.content().size());
        assertEquals(0, new BigDecimal("150.00").compareTo(result.content().get(0).balanceAmount()));
        assertEquals(PaymentStatus.PARCIAL, result.content().get(0).paymentStatus());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(orders).findByStatusAndPaymentStatusNot(
                eq(ServiceOrderStatus.FINALIZADA), eq(PaymentStatus.PAGA), pageable.capture());
        Sort.Order order = pageable.getValue().getSort().getOrderFor("completedAt");
        assertEquals(Sort.Direction.ASC, order.getDirection());
    }

    @Test
    void ordenacaoPorCampoDesconhecidoCaiNoPadrao() {
        when(orders.findByStatusAndPaymentStatusNot(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.receivables(PageRequest.of(0, 20, Sort.by("clientPassword")));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(orders).findByStatusAndPaymentStatusNot(any(), any(), pageable.capture());
        assertEquals(Sort.Direction.ASC, pageable.getValue().getSort().getOrderFor("completedAt").getDirection());
    }

    @Test
    void totalEmAbertoSemOrdensEhZero() {
        when(orders.sumReceivable()).thenReturn(null);
        assertEquals(BigDecimal.ZERO, service.receivableTotal());
    }

    @Test
    void totalEmAbertoVemDaSomaDoBanco() {
        when(orders.sumReceivable()).thenReturn(new BigDecimal("340.50"));
        assertEquals(new BigDecimal("340.50"), service.receivableTotal());
    }
}
