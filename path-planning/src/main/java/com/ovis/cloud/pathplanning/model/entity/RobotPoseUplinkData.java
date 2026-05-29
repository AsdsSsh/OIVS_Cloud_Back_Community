package com.ovis.cloud.pathplanning.model.entity;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RobotPoseUplinkData {

	private Integer schema_version;

	private String packet_type;

	private String packet_label;

	private String data_type;

	private String robot_id;

	private String coordinate_system;

	private Position position;

	private String control_mode;

	private String controller;

	private Double battery_level;

	private String task_id;

	private String task_stage;

	private String task_status;

	private Long timestamp_ns;

	@Data
	@Builder
	@AllArgsConstructor
	@NoArgsConstructor
	public static class Position {

		private Boolean available;

		private String fusion_state;

		private Double lat;

		private Double lon;

		private Double alt;

		private Integer fix_type;

		private Integer num_sv;

		private Long timestamp_ns;

		private Map<String, Object> map_pose;

		private Map<String, Object> alignment;
	}
}
