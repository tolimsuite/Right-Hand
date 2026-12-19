package cn.tolim.righthand.communal.integration.oss.annotation;

import cn.tolim.righthand.communal.integration.oss.serializer.MediaUrlJsonArrayDeserializer;
import cn.tolim.righthand.communal.integration.oss.serializer.MediaUrlJsonArraySerializer;
import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@JacksonAnnotationsInside
@JsonSerialize(using = MediaUrlJsonArraySerializer.class)
@JsonDeserialize(using = MediaUrlJsonArrayDeserializer.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface MediaUrlJsonArray {}
