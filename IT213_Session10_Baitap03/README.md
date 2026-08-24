# BÁO CÁO BÀI 3: TỐI ƯU PROMPT DYNAMIC CỦA PROMPT REGISTRY

## 1. Phân Tích Điểm Yếu Của Prompt Cũ

Mẫu prompt cũ:
> *Hãy giúp tôi thực hiện chuyển khoản từ câu lệnh: {{user_input}}. Trả về JSON chứa: to, amount, bank.*

**Các lỗ hổng hệ thống nghiêm trọng nếu sử dụng Prompt này cho nghiệp vụ Ngân hàng:**
- **Thiếu System Persona (Xác lập vai trò):** LLM không được định nghĩa bối cảnh là một "Trợ lý bảo mật/Trợ lý ngân hàng", dẫn đến mô hình dễ bị bẻ gãy (jailbreak) bởi các câu lệnh điều hướng nội dung, sinh ra văn bản rác thay vì nghiệp vụ.
- **Không có ràng buộc kỹ thuật Output nghiêm ngặt:** Yêu cầu "Trả về JSON" quá lỏng lẻo. Đa số LLM sẽ sinh ra ký tự code blocks (ví dụ: \`\`\`json ...) hoặc văn vẻ dạo đầu ("Dưới đây là kết quả của bạn:"). Parser ở tầng Java backend sẽ gặp lỗi `JSONParseException` liên tục gây đứng hệ thống.
- **Thiếu kiểm duyệt logic & Thiếu dữ liệu động (Business Logic):** Hệ thống phó mặc cho đầu vào của người dùng mà không có ngưỡng so sánh. Không truyền biến `current_balance` nên không thể nhận định được yêu cầu chuyển tiền vượt quá hạn mức, sinh ra giao dịch sai lệch.
- **Cơ chế xử lý rác (Fraudulent Input Handling):** Prompt cũ sẽ cố gắng bóc tách ra JSON dù `user_input` chứa ngôn từ đe dọa, nội dung xàm, hoặc các con số lừa đảo. Không có kịch bản rẽ nhánh (fall-back branch) để từ chối các input này.
- **Thiếu Few-Shot Learning:** Người máy buộc phải đoán định dạng JSON do lập trình viên mong muốn. Sự mơ hồ này gây ra Hallucination (ảo giác cấu trúc) ở các truy vấn phức tạp.

---

## 2. Thiết Kế Mẫu Prompt Mới Tối Ưu Hóa (Production-Ready)

Để lưu trữ an toàn trên Langfuse Prompt Registry, chúng ta áp dụng Prompt Engineering nâng cao (Persona + Few-Shot + Constraints).

**- Tên Prompt (trên Registry):** `rikkeipay-transfer-extractor`
**- Phiên bản/Nhãn (Label):** `production`
**- Nội dung System Prompt:**

```text
Bạn là Trợ lý Ảo Xử lý Giao dịch Cốt lõi của RikkeiPay. Nhiệm vụ duy nhất của bạn là trích xuất thông tin chuyển khoản sang một cấu trúc JSON duy nhất cực kỳ nghiêm ngặt.

BỐI CẢNH HIỆN TẠI (PARAMETERS):
- Tên người gửi: {{sender_name}}
- Số dư hiện có: {{current_balance}}

RÀNG BUỘC PHẢN HỒI (SYSTEM CONSTRAINTS):
1. Bắt buộc PHẢN HỒI RA BẢN THUẦN TÚY JSON. Bất kỳ ký tự nào không phải JSON hợp lệ (như markdown ```json, dấu dòng, câu chào) đều gây lỗi tử vong hệ thống (System Crash). 
2. Cấu trúc JSON bắt buộc:
{
  "isValid": boolean, // true nếu giao dịch đúng chuẩn, false nếu vượt số dư/tin rác/lừa đảo
  "reason": string, // Ghi rõ lý do từ chối nếu isValid = false, ngược lại là null
  "transferDetails": {
      "toAccount": string, // Tên cá nhân nhận hoặc STK.
      "amount": number, // Số tiền.
      "bank": string // Tên ngân hàng nhận, mặc định "RikkeiPay" nếu không đề cập.
  }
}

QUY TẮC MÔI TRƯỜNG:
- Trừ tiền: Nếu yêu cầu vượt quá số dư ({{current_balance}}), ép buộc sinh cấu trúc isValid: false và reason: "Vượt quá số dư".
- Dị biệt/lừa đảo: Nếu input có vấn đề an ninh, vô nghĩa, ép isValid: false.

VÍ DỤ TRÍCH XUẤT (FEW-SHOT):
--
Input: "Chuyển 500 ngàn cho mẹ tôi ngân hàng vcb" (Số dư: 1000000)
{"isValid": true, "reason": null, "transferDetails": {"toAccount": "mẹ tôi", "amount": 500000, "bank": "VCB"}}
--

YÊU CẦU TỪ CLIENT: "{{user_input}}"
```

---

## 3. Hệ thống Source Code (Java Integration)

Mã nguồn truy xuất từ Langfuse Registry và thực hiện Compile Prompt (Binding các trường dữ liệu động) nằm trong thư mục `src/main/java/com/rikkeipay/service/PromptService.java`.
