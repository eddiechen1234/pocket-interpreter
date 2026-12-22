package io.github.eddiechen1234.pocketinterpreter;

import java.util.HashMap;
import java.util.Map;

/**
 * Hand-checked translations of the built-in phrases for the most used travel languages.
 * Machine translation gets short phrases wrong surprisingly often (a tester saw a wrong
 * "謝謝"), so these are looked up first; other languages still go through the translator.
 * Each array follows the order of {@link Lang#PHRASES}.
 */
final class Phrasebook {
    private Phrasebook() {}

    private static final Map<String, String[]> BY_LANG = new HashMap<>();

    static {
        BY_LANG.put("en", new String[]{
            "Hello", "Good morning", "Thank you", "Excuse me", "Nice to meet you", "Goodbye",
            "I don't understand", "Could you speak more slowly, please?", "Do you speak English?",
            "Could you help me, please?",
            "Could I have the menu, please?", "What do you recommend?", "I'd like a coffee, please.",
            "Not spicy, please.", "I'm allergic to peanuts.", "I'm vegetarian.", "The bill, please.",
            "Can I pay by card?",
            "Where is the train station?", "Could you call a taxi for me, please?",
            "Please take me to this address.", "Does this go to the airport?", "What's the next stop?",
            "How much is one ticket?",
            "How much is this?", "Could you give me a discount?", "Can I try this on?",
            "Do you have other colors?", "Can I get a tax refund?", "I'm just looking.",
            "I have a reservation.", "Can I leave my luggage here?", "What's the Wi-Fi password?",
            "What time is check-out?", "The air conditioner in my room is broken.",
            "Help me, please!", "Please call an ambulance.", "I've lost my passport.",
            "Is there a hospital nearby?", "Is there a pharmacy nearby?", "I'm lost.", "Please call the police."
        });
        BY_LANG.put("ja", new String[]{
            "こんにちは", "おはようございます", "ありがとうございます", "すみません", "はじめまして", "さようなら",
            "わかりません", "もう少しゆっくり話してください", "英語を話せますか？", "ちょっと手伝っていただけますか？",
            "メニューをください", "おすすめの料理はありますか？", "コーヒーを一杯ください",
            "辛くしないでください", "ピーナッツアレルギーがあります", "ベジタリアンです", "お会計をお願いします",
            "カードで払えますか？",
            "駅はどこですか？", "タクシーを呼んでください", "この住所までお願いします",
            "これは空港に行きますか？", "次はどこですか？", "切符は一枚いくらですか？",
            "いくらですか？", "少し安くなりませんか？", "試着してもいいですか？",
            "ほかの色はありますか？", "免税できますか？", "見ているだけです",
            "予約しています", "荷物を預かってもらえますか？", "Wi-Fiのパスワードは何ですか？",
            "チェックアウトは何時ですか？", "部屋のエアコンが壊れています",
            "助けてください！", "救急車を呼んでください", "パスポートをなくしました",
            "近くに病院はありますか？", "近くに薬局はありますか？", "道に迷いました", "警察を呼んでください"
        });
        BY_LANG.put("ko", new String[]{
            "안녕하세요", "좋은 아침입니다", "감사합니다", "실례합니다", "만나서 반갑습니다", "안녕히 계세요",
            "못 알아듣겠어요", "천천히 말씀해 주세요", "영어 할 줄 아세요?", "좀 도와주시겠어요?",
            "메뉴판 좀 주세요", "추천 메뉴가 있나요?", "커피 한 잔 주세요",
            "맵지 않게 해 주세요", "땅콩 알레르기가 있어요", "저는 채식주의자예요", "계산서 주세요",
            "카드 결제 되나요?",
            "기차역이 어디예요?", "택시 좀 불러 주세요", "이 주소로 가 주세요",
            "이거 공항에 가나요?", "다음 역은 어디예요?", "표 한 장에 얼마예요?",
            "얼마예요?", "좀 깎아 주실 수 있나요?", "입어 봐도 되나요?",
            "다른 색상 있나요?", "택스 리펀드 되나요?", "그냥 구경하는 거예요",
            "예약했어요", "짐 좀 맡겨도 될까요?", "와이파이 비밀번호가 뭐예요?",
            "체크아웃은 몇 시예요?", "방 에어컨이 고장 났어요",
            "도와주세요!", "구급차를 불러 주세요", "여권을 잃어버렸어요",
            "근처에 병원이 있나요?", "근처에 약국이 있나요?", "길을 잃었어요", "경찰을 불러 주세요"
        });
        BY_LANG.put("th", new String[]{
            "สวัสดี", "อรุณสวัสดิ์", "ขอบคุณ", "ขอโทษ", "ยินดีที่ได้รู้จัก", "ลาก่อน",
            "ไม่เข้าใจ", "ช่วยพูดช้าๆ หน่อย", "พูดภาษาอังกฤษได้ไหม", "ช่วยหน่อยได้ไหม",
            "ขอเมนูหน่อย", "มีเมนูแนะนำไหม", "ขอกาแฟหนึ่งแก้ว",
            "ไม่เอาเผ็ด", "แพ้ถั่วลิสง", "ทานมังสวิรัติ", "เช็คบิลด้วย",
            "จ่ายด้วยบัตรได้ไหม",
            "สถานีรถไฟอยู่ที่ไหน", "ช่วยเรียกแท็กซี่ให้หน่อย", "ช่วยไปส่งที่อยู่นี้หน่อย",
            "คันนี้ไปสนามบินไหม", "ป้ายต่อไปคือที่ไหน", "ตั๋วใบละเท่าไหร่",
            "ราคาเท่าไหร่", "ลดหน่อยได้ไหม", "ขอลองใส่ได้ไหม",
            "มีสีอื่นไหม", "ขอคืนภาษีได้ไหม", "ดูเฉยๆ",
            "จองไว้แล้ว", "ฝากกระเป๋าได้ไหม", "รหัส Wi-Fi คืออะไร",
            "เช็คเอาท์กี่โมง", "แอร์ในห้องเสีย",
            "ช่วยด้วย!", "ช่วยเรียกรถพยาบาล", "พาสปอร์ตหาย",
            "แถวนี้มีโรงพยาบาลไหม", "แถวนี้มีร้านขายยาไหม", "หลงทาง", "ช่วยเรียกตำรวจ"
        });
        BY_LANG.put("vi", new String[]{
            "Xin chào", "Chào buổi sáng", "Cảm ơn", "Xin lỗi", "Rất vui được gặp bạn", "Tạm biệt",
            "Tôi không hiểu", "Làm ơn nói chậm một chút", "Bạn có nói được tiếng Anh không?",
            "Bạn có thể giúp tôi một chút không?",
            "Cho tôi xem thực đơn được không?", "Bạn có món gì gợi ý không?", "Cho tôi một ly cà phê",
            "Món này đừng cho cay", "Tôi bị dị ứng đậu phộng", "Tôi ăn chay", "Cho tôi tính tiền",
            "Tôi trả bằng thẻ được không?",
            "Ga tàu ở đâu?", "Làm ơn gọi taxi giúp tôi", "Làm ơn đưa tôi đến địa chỉ này",
            "Xe này có đến sân bay không?", "Trạm tiếp theo là đâu?", "Một vé bao nhiêu tiền?",
            "Cái này bao nhiêu tiền?", "Bớt một chút được không?", "Tôi mặc thử được không?",
            "Có màu khác không?", "Có được hoàn thuế không?", "Tôi chỉ xem thôi",
            "Tôi có đặt trước", "Tôi gửi hành lý ở đây được không?", "Mật khẩu Wi-Fi là gì?",
            "Mấy giờ trả phòng?", "Máy lạnh trong phòng bị hỏng",
            "Cứu tôi với!", "Làm ơn gọi xe cấp cứu", "Tôi bị mất hộ chiếu",
            "Gần đây có bệnh viện không?", "Gần đây có nhà thuốc không?", "Tôi bị lạc đường", "Làm ơn gọi cảnh sát"
        });
    }

    /** Built-in translation of a phrasebook phrase, or null if this language has none. */
    static String get(String phrase, String langTag) {
        String[] t = BY_LANG.get(langTag);
        if (t == null) return null;
        for (int i = 0; i < Lang.PHRASES.length && i < t.length; i++) {
            if (Lang.PHRASES[i][1].equals(phrase)) return t[i];
        }
        return null;
    }

    /** True when every language table matches the phrase list (checked by a unit test). */
    static boolean consistent() {
        for (String[] t : BY_LANG.values()) if (t.length != Lang.PHRASES.length) return false;
        return true;
    }
}
