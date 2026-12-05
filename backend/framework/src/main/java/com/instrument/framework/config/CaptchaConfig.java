package com.instrument.framework.config;

import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.google.code.kaptcha.util.Config;
import static com.google.code.kaptcha.Constants.*;

/**
 * 验证码配置
 *
 * @author instrument
 */
@Configuration
public class CaptchaConfig
{
    @Bean(name = "captchaProducer")
    public DefaultKaptcha getKaptchaBean()
    {
        Properties properties = imageProperties();
        properties.setProperty(KAPTCHA_SESSION_CONFIG_KEY, "kaptchaCode");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_CHAR_STRING, "23456789ACDEFGHJKMNPRTUVWXY");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_CHAR_LENGTH, "4");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_FONT_SIZE, "46");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_CHAR_SPACE, "6");
        DefaultKaptcha producer = new DefaultKaptcha();
        producer.setConfig(new Config(properties));
        return producer;
    }

    @Bean(name = "captchaProducerMath")
    public DefaultKaptcha getKaptchaBeanMath()
    {
        Properties properties = imageProperties();
        properties.setProperty(KAPTCHA_SESSION_CONFIG_KEY, "kaptchaCodeMath");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_IMPL, KaptchaTextCreator.class.getName());
        properties.setProperty(KAPTCHA_TEXTPRODUCER_FONT_SIZE, "38");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_CHAR_SPACE, "3");
        DefaultKaptcha producer = new DefaultKaptcha();
        producer.setConfig(new Config(properties));
        return producer;
    }

    private Properties imageProperties()
    {
        Properties properties = new Properties();
        properties.setProperty(KAPTCHA_BORDER, "no");
        properties.setProperty(KAPTCHA_IMAGE_WIDTH, "192");
        properties.setProperty(KAPTCHA_IMAGE_HEIGHT, "64");
        properties.setProperty(KAPTCHA_BACKGROUND_CLR_FROM, "248,251,255");
        properties.setProperty(KAPTCHA_BACKGROUND_CLR_TO, "237,244,250");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_FONT_COLOR, "18,43,65");
        properties.setProperty(KAPTCHA_TEXTPRODUCER_FONT_NAMES, "SansSerif");
        properties.setProperty(KAPTCHA_OBSCURIFICATOR_IMPL, ReadableCaptchaGimpy.class.getName());
        return properties;
    }
}
