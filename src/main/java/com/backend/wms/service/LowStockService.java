package com.backend.wms.service;

import com.backend.wms.entity.Notification;
import com.backend.wms.entity.Product;
import com.backend.wms.entity.User;
import com.backend.wms.repository.NotificationRepository;
import com.backend.wms.repository.ProductRepository;
import com.backend.wms.repository.StockRepository;
import com.backend.wms.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LowStockService {

    private final ProductRepository productRepository;
    private final StockRepository stockRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final EmailService emailService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void check(Long productId) {
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null || product.getMinStock() == null) return;

        long available = stockRepository.sumAvailable(productId);
        if (available <= product.getMinStock()) {
            if (productRepository.markLowStockNotified(productId) == 1) {
                notifyUsers(product, available);
            }
        } else {
            productRepository.clearLowStockNotified(productId);
        }
    }

    private void notifyUsers(Product p, long available) {
        String title = "Low stock: " + p.getProductName();
        String message = "Available " + available + " " + (p.getUnit() == null ? "" : p.getUnit())
                + " (minimum " + p.getMinStock() + "), SKU " + p.getProductSku();

        List<User> recipients = userRepository.findAllByRoleInAndEnabledTrue(List.of("ADMIN", "MANAGER"));
        for (User u : recipients) {
            Notification n = new Notification();
            n.setUser(u);
            n.setType("LOW_STOCK");
            n.setTitle(title);
            n.setMessage(message);
            n.setLink("/stock");
            n.setCreatedAt(LocalDateTime.now());
            notificationRepository.save(n);
            emailService.send(u.getEmail(), title, message + "\n\nOpen the app to see details.");
        }
    }
}
