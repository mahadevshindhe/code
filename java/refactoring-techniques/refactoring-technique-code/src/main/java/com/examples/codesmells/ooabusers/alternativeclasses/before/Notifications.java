package com.examples.codesmells.ooabusers.alternativeclasses.before;

/**
 * Smell: Alternative Classes with Different Interfaces — EmailSender and SmsGateway do the same job
 * (send a message to someone), but their methods have different names and different parameter orders.
 * Every caller has to branch on which one it is using.
 */
public class Notifications {

    public static class EmailSender {
        public void sendEmail(String toAddress, String subject, String body) {
            System.out.println("EMAIL to " + toAddress + ": [" + subject + "] " + body);
        }
    }

    public static class SmsGateway {
        public boolean deliverText(String text, String phoneNumber) {
            System.out.println("SMS to " + phoneNumber + ": " + text);
            return true;
        }
    }

    private final EmailSender email = new EmailSender();
    private final SmsGateway sms = new SmsGateway();

    public void notifyUser(String channel, String recipient, String message) {
        if (channel.equals("email")) {
            email.sendEmail(recipient, "Notification", message);
        } else if (channel.equals("sms")) {
            sms.deliverText(message, recipient);
        } else {
            throw new IllegalArgumentException("Unknown channel " + channel);
        }
    }
}
