package com.rikkeipay.service;

import io.langfuse.client.LangfuseClient;
import io.langfuse.client.resources.prompts.requests.GetPromptRequest;
import io.langfuse.client.resources.prompts.types.Prompt;
import io.langfuse.client.resources.prompts.types.TextPrompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class PromptService {

    @Autowired
    private LangfuseClient langfuseClient;

    /**
     * Tải xuống mẫu Prompt từ Langfuse Registry và lấp đầy các tham số động
     * 
     * @param senderName Tên người dùng đang thực hiện giao dịch
     * @param currentBalance Số dư thực tế trong ngân hàng của người dùng
     * @param userInput Câu lệnh mà người dùng nhập vào (chưa qua xử lý)
     * @return String: Chuỗi Prompt hoàn chỉnh sẵn sàng gọi Spring AI / OpenAI
     */
    public String buildDynamicTransferPrompt(String senderName, double currentBalance, String userInput) {
        try {
            // 1. Gửi Request lấy Prompt có tên "rikkeipay-transfer-extractor" đang được gắn nhãn "production"
            Prompt promptEntity = langfuseClient.prompts().get(
                GetPromptRequest.builder()
                    .name("rikkeipay-transfer-extractor")
                    .label("production")
                    .build()
            );

            // Kiểm tra tính hợp lệ của dòng prompt
            if (promptEntity instanceof TextPrompt) {
                TextPrompt textPrompt = (TextPrompt) promptEntity;
                
                // 2. Tạo Map dữ liệu động để Binding theo tiêu chuẩn Mustache/Handlebars
                Map<String, Object> dynamicVariables = new HashMap<>();
                dynamicVariables.put("sender_name", senderName);
                dynamicVariables.put("current_balance", currentBalance);
                dynamicVariables.put("user_input", userInput);

                // 3. Compile thành câu Prompt hoàn thiện bằng SDK Langfuse (Tự động thay {{var}} thành value)
                String compiledPrompt = textPrompt.compile(dynamicVariables);
                
                System.out.println("Prompt compiled successfully from Registry!");
                return compiledPrompt;
                
            } else {
                throw new IllegalStateException("Hệ thống RikkeiPay chỉ đang hỗ trợ định dạng TextPrompt.");
            }
            
        } catch (Exception ex) {
            System.err.println("Xảy ra lỗi lúc trích xuất Prompt từ Registry: " + ex.getMessage());
            
            // Cơ chế rẽ nhánh an toàn (Fallback/Resilience) khi kết nối đứt gãy
            return getFallbackPrompt(senderName, currentBalance, userInput);
        }
    }

    /**
     * Xử lý lỗi trong trường hợp máy chủ Langfuse Cloud sập - Giữ mạng ổn định
     */
    private String getFallbackPrompt(String senderName, double currentBalance, String userInput) {
        return String.format(
            "Bạn là Trợ lý AI RikkeiPay (Chế độ ngoại tuyến). " +
            "Người gửi %s hiện có số dư %.2f VND. Phân tích lệnh sau thành JSON thuần: \"%s\"", 
            senderName, currentBalance, userInput
        );
    }
}
