package com.instrument.framework.config;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.QuadCurve2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.ThreadLocalRandom;
import com.google.code.kaptcha.GimpyEngine;

public class ReadableCaptchaGimpy implements GimpyEngine
{
    @Override
    public BufferedImage getDistortedImage(BufferedImage text)
    {
        int width = text.getWidth();
        int height = text.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Graphics2D graphics = image.createGraphics();
        try
        {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setColor(new Color(163, 184, 202));
            double startY = random.nextInt(height / 4, height * 3 / 4);
            double endY = random.nextInt(height / 4, height * 3 / 4);
            graphics.draw(new QuadCurve2D.Double(0, startY, width / 2.0, height, width, endY));
            AffineTransform rotation = AffineTransform.getRotateInstance(
                Math.toRadians(random.nextDouble(-3, 3)), width / 2.0, height / 2.0);
            graphics.drawImage(text, rotation, null);
        }
        finally
        {
            graphics.dispose();
        }
        return image;
    }
}
