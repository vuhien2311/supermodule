package com.adflex.tracking.service;

import com.adflex.profile.entity.Lead;
import com.adflex.profile.event.PaymentConfirmedEvent; // Import Event
import com.adflex.profile.repository.LeadRepository;

import com.adflex.tracking.dto.PaymentCallbackRequest;
import com.adflex.tracking.entity.LeadProgress;
import com.adflex.tracking.entity.Order;
import com.adflex.tracking.enums.MilestoneStatus;
import com.adflex.tracking.enums.PaymentStatus;
import com.adflex.tracking.repository.LeadProgressRepository;
import com.adflex.tracking.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final OrderRepository orderRepo;
    private final LeadProgressRepository progressRepo;

    // Thêm 2 dependency này:
    private final LeadRepository leadRepository;
    private final ApplicationEventPublisher eventPublisher;

    public Order pay(String orderId) {
        return handlePayment(orderId, true);
    }

    public Order callback(PaymentCallbackRequest request) {
        boolean success = request != null && Boolean.TRUE.equals(request.getSuccess());
        return handlePayment(request.getOrderId(), success);
    }

    private Order handlePayment(String orderId, boolean success) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found"));

        if (!success) return order;

        if (order.getPaymentStatus() != PaymentStatus.PAID) {
            order.setPaymentStatus(PaymentStatus.PAID);
            order.setPaidAt(LocalDateTime.now());
            orderRepo.save(order);

            // === [THÊM ĐOẠN NÀY] Bắn thông báo Telegram ===
            Lead lead = leadRepository.findById(UUID.fromString(order.getLeadId())).orElse(null);
            if (lead != null) {
                eventPublisher.publishEvent(new PaymentConfirmedEvent(
                        order.getLeadId(),
                        lead.getPhone(),
                        lead.getFullName(),
                        order.getPackageCode()
                ));
            }
        }

        // Logic mở khóa bước tiếp theo (giữ nguyên)
        LeadProgress lp = progressRepo.findByLeadIdAndMilestoneCode(order.getLeadId(), "STEP_DKDN");
        if (lp != null && lp.getStatus() == MilestoneStatus.WAITING_PAYMENT) {
            lp.setStatus(MilestoneStatus.IN_PROGRESS);
            lp.setStartedAt(LocalDateTime.now());
            progressRepo.save(lp);
        }

        return order;
    }
}