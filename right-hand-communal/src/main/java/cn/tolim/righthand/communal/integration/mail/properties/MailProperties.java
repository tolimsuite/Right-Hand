package cn.tolim.righthand.communal.integration.mail.properties;

import lombok.Data;

@Data
public class MailProperties {

    private Boolean enabled;

    private String host;

    private Integer port;

    private Boolean auth;

    private String user;

    private String pass;

    private String from;

    private Boolean starttlsEnable;

    private Boolean sslEnable;

    private Long timeout;

    private Long connectionTimeout;
}
