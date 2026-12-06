package kr.medicode.item;

/** 병합으로 만들거나 고칠 원내 품목 한 줄(hospital_item). */
public record HospitalItemRow(String hospCode, long firstNoticeId, int appearCount, String insCode, String ingredient,
                              String spec, String form, String bidGroup, boolean exitPrevent,
                              String company) {
}
