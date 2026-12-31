# 保留自定义 View 的 XML 构造器（反射 inflate 需要）
-keepclasseswithmembers class com.qw.marquee.widget.** {
    public <init>(android.content.Context, android.util.AttributeSet);
}