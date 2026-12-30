package ru.pomnyu.local;

import java.io.*;
import java.time.*;
import javax.sound.sampled.*;

public class TinyNative {
    public static void main(String[] args) throws Exception {
        for(int pass=0;pass<2;pass++) {
            try(TinySpeech t=new TinySpeech("en-ru-uk.tzf","silero_vad.onnx");
                AudioInputStream wav=AudioSystem.getAudioInputStream(new File("test.wav"))) {
                byte[] chunk=new byte[3200];
                short[] samples=new short[1600];
                for(int i=0;i<100;i++) {
                    int n=wav.read(chunk);
                    if(n<0) { java.util.Arrays.fill(chunk,(byte)0); n=chunk.length; }
                    for(int k=0;k<n/2;k++) samples[k]=(short)((chunk[2*k]&255)|(chunk[2*k+1]<<8));
                    if(t.push(samples,n/2)) break;
                }
                String text=t.finish();
                System.out.println(text);
                LocalDateTime now=LocalDate.now().atTime(9,0);
                When result=When.parse(text.replaceFirst("[.]$",""),now);
                if(!result.text.equals("Позвонить маме")||!now.plusDays(1).withHour(20).equals(result.due))
                    throw new AssertionError(result.text+" "+result.due);
            } finally { TinySpeech.unload(); }
        }
    }
}
