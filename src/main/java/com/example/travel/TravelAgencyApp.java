package com.example.travel;

import java.util.Scanner;
import java.util.ArrayList;
import java.util.List;

public class TravelAgencyApp {

    // 辅助类用于存储选项
    private static class Option {
        String name;
        String className;
        Option(String name, String className) {
            this.name = name;
            this.className = className;
        }
    }

    // 解析配置的选项
    private static List<Option> parseOptions(String optionsStr) {
        List<Option> options = new ArrayList<>();
        if (optionsStr != null && !optionsStr.trim().isEmpty()) {
            String[] items = optionsStr.split(",");
            for (String item : items) {
                String[] parts = item.split(":");
                if (parts.length == 2) {
                    options.add(new Option(parts[0].trim(), parts[1].trim()));
                }
            }
        }
        return options;
    }

    public static void main(String[] args) {
        System.out.println("====== 欢迎使用旅行社行程管理系统 ======");

        BeanFactory factory = new BeanFactory("travel.properties");

        List<Option> vehicleOptions = parseOptions(factory.getProperty("vehicle.options"));
        List<Option> hotelOptions = parseOptions(factory.getProperty("hotel.options"));

        Scanner scanner = new Scanner(System.in);

        System.out.println("\n[第一步] 选择交通工具：");
        for (int i = 0; i < vehicleOptions.size(); i++) {
            System.out.println((i + 1) + ". " + vehicleOptions.get(i).name);
        }
        System.out.println("0. 不需要交通工具");
        System.out.print("请输入选项 (0-" + vehicleOptions.size() + "): ");
        
        int vChoice = 0;
        if (scanner.hasNextInt()) {
            vChoice = scanner.nextInt();
        }

        if (vChoice > 0 && vChoice <= vehicleOptions.size()) {
            Option opt = vehicleOptions.get(vChoice - 1);
            factory.setProperty("vehicle_instance", opt.className);
            System.out.println("已选择: " + opt.name);
        } else {
            factory.setProperty("vehicle_instance", null);
            System.out.println("未选择交通工具。");
        }

        System.out.println("\n[第二步] 选择酒店：");
        for (int i = 0; i < hotelOptions.size(); i++) {
            System.out.println((i + 1) + ". " + hotelOptions.get(i).name);
        }
        System.out.println("0. 不需要酒店");
        System.out.print("请输入选项 (0-" + hotelOptions.size() + "): ");
        
        int hChoice = 0;
        if (scanner.hasNextInt()) {
            hChoice = scanner.nextInt();
        }

        if (hChoice > 0 && hChoice <= hotelOptions.size()) {
            Option opt = hotelOptions.get(hChoice - 1);
            factory.setProperty("hotel_instance", opt.className);
            System.out.println("已选择: " + opt.name);
        } else {
            factory.setProperty("hotel_instance", null);
            System.out.println("未选择酒店。");
        }

        System.out.println("\n[第三步] 正在生成并打印行程单...");
        
        System.out.println("\n--- 交通安排 ---");
        Vehicle vehicle = (Vehicle) factory.getBean("vehicle_instance");
        if (vehicle != null) {
            vehicle.go();
        } else {
            System.out.println("无交通工具安排。");
        }

        System.out.println("\n--- 住宿安排 ---");
        Hotel hotel = (Hotel) factory.getBean("hotel_instance");
        if (hotel != null) {
            hotel.unPack();
        } else {
            System.out.println("无酒店住宿安排。");
        }

        System.out.println("\n====== 行程生成完毕 ======");
        
        scanner.close();
    }
}
