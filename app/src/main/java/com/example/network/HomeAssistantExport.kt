package com.example.network

import com.example.data.local.CameraEntity
import com.example.data.model.CameraProtocol

object HomeAssistantExport {
    fun buildYaml(camera: CameraEntity): String {
        val slug = camera.name
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "a9_camera_${camera.id}" }

        return when (camera.protocolEnum()) {
            CameraProtocol.NAXCLOW_BRIDGE -> {
                val base = "http://${camera.host}:${camera.port}"
                val devId = camera.cameraId.ifBlank { "CAMERA_ID" }
                """
                # Home Assistant configuration.yaml для «${camera.name}»
                # Источник: a9-camera-ha-add-on (${camera.host}:${camera.port})

                camera:
                  - platform: mjpeg
                    name: "${camera.name}"
                    mjpeg_url: "$base/dev/$devId/live"
                    still_image_url: "$base/dev/$devId/snapshot"

                rest_command:
                  ${slug}_ir_on:
                    url: "$base/dev/$devId/cmd?code=202&IrLed=1"
                  ${slug}_ir_off:
                    url: "$base/dev/$devId/cmd?code=202&IrLed=0"
                  ${slug}_led_on:
                    url: "$base/dev/$devId/cmd?code=210&instLed=1"
                  ${slug}_led_off:
                    url: "$base/dev/$devId/cmd?code=210&instLed=0"
                  ${slug}_flip_180:
                    url: "$base/dev/$devId/cmd?code=216&mirrorFlip=4"
                  ${slug}_flip_reset:
                    url: "$base/dev/$devId/cmd?code=216&mirrorFlip=0"
                  ${slug}_reboot:
                    url: "$base/dev/$devId/cmd?code=299&reboot=1"
                """.trimIndent()
            }

            CameraProtocol.HTTP_MJPEG -> {
                val stream = camera.resolvedStreamUrl()
                val snap = camera.resolvedSnapshotUrl()
                """
                # Home Assistant configuration.yaml для «${camera.name}»
                camera:
                  - platform: mjpeg
                    name: "${camera.name}"
                    mjpeg_url: "$stream"
                    still_image_url: "$snap"
                """.trimIndent()
            }

            CameraProtocol.AP_UDP_DIRECT -> """
                # «${camera.name}» работает в прямом режиме AP (UDP ${camera.host}:${camera.port})
                # Для Home Assistant рекомендуется локальный мост (cam-reverse / V720 add-on),
                # либо ретрансляция в MJPEG/RTSP через go2rtc.
                # Параметры камеры:
                #   Host: ${camera.host}
                #   Video trigger UDP port: ${camera.port} (payload: "Bv")
                #   Heartbeat UDP port: ${camera.auxPort} (payload: "0f")
                """.trimIndent()

            CameraProtocol.PPPP_LAN -> """
                # «${camera.name}» работает по протоколу PPPP/iLnkP2P
                #   Host: ${camera.host}:${camera.port}
                #   UID: ${camera.uid.ifBlank { "не указан" }}
                # В Home Assistant подключите через go2rtc / cam-reverse bridge:
                #   stream: rtsp://HA_IP:8554/$slug
                """.trimIndent()
        }
    }
}
