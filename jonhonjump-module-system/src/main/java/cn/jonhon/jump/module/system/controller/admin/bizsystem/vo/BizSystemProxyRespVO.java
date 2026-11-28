package cn.jonhon.jump.module.system.controller.admin.bizsystem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 系统明细 IP 端口到 nginx 端口")
@Data
public class BizSystemProxyRespVO {

    @Schema(description = "源站 IP")
    private String ip;

    @Schema(description = "源站端口")
    private Integer port;

    @Schema(description = "nginx 映射端口")
    private Integer nginxPort;

}
