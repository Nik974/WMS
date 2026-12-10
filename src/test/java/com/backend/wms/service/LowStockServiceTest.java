package com.backend.wms.service;

import com.backend.wms.entity.Notification;
import com.backend.wms.entity.Product;
import com.backend.wms.entity.User;
import com.backend.wms.repository.NotificationRepository;
import com.backend.wms.repository.ProductRepository;
import com.backend.wms.repository.StockRepository;
import com.backend.wms.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LowStockServiceTest {

    @InjectMocks
    private LowStockService lowStockService;

    @Mock
    private ProductRepository productRepository;
    @Mock
    private StockRepository stockRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private EmailService emailService;

    private Product product(Integer min) {
        Product p = new Product();
        p.setId(1L);
        p.setProductName("Milk");
        p.setProductSku("M-1");
        p.setUnit("pcs");
        p.setMinStock(min);
        return p;
    }

    private User user(Long id, String email) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        return u;
    }

    @Test
    void check_ShouldDoNothing_WhenProductMissing() {
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        lowStockService.check(1L);

        verifyNoInteractions(stockRepository, notificationRepository, emailService);
    }

    @Test
    void check_ShouldDoNothing_WhenNoThreshold() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product(null)));

        lowStockService.check(1L);

        verifyNoInteractions(stockRepository, notificationRepository, emailService);
    }

    @Test
    void check_ShouldNotifyAllRecipients_WhenFirstDropBelowThreshold() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product(10)));
        when(stockRepository.sumAvailable(1L)).thenReturn(5L);
        when(productRepository.markLowStockNotified(1L)).thenReturn(1);
        when(userRepository.findAllByRoleInAndEnabledTrue(List.of("ADMIN", "MANAGER")))
                .thenReturn(List.of(user(1L, "a@test.com"), user(2L, "m@test.com")));

        lowStockService.check(1L);

        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).save(cap.capture());
        assertTrue(cap.getAllValues().stream().allMatch(n ->
                n.getType().equals("LOW_STOCK") && n.getTitle().contains("Milk") && !n.isRead()));
        verify(emailService).send(eq("a@test.com"), contains("Milk"), anyString());
        verify(emailService).send(eq("m@test.com"), contains("Milk"), anyString());
    }

    @Test
    void check_ShouldTreatEqualToThresholdAsLow() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product(10)));
        when(stockRepository.sumAvailable(1L)).thenReturn(10L);
        when(productRepository.markLowStockNotified(1L)).thenReturn(1);
        when(userRepository.findAllByRoleInAndEnabledTrue(anyCollection())).thenReturn(List.of());

        lowStockService.check(1L);

        verify(productRepository).markLowStockNotified(1L);
    }

    @Test
    void check_ShouldNotNotifyTwice_WhenAlreadyFlagged() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product(10)));
        when(stockRepository.sumAvailable(1L)).thenReturn(3L);
        when(productRepository.markLowStockNotified(1L)).thenReturn(0);

        lowStockService.check(1L);

        verifyNoInteractions(notificationRepository, emailService, userRepository);
    }

    @Test
    void check_ShouldClearFlag_WhenStockRecovered() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(product(10)));
        when(stockRepository.sumAvailable(1L)).thenReturn(50L);

        lowStockService.check(1L);

        verify(productRepository).clearLowStockNotified(1L);
        verify(productRepository, never()).markLowStockNotified(any());
        verifyNoInteractions(notificationRepository, emailService);
    }
}
