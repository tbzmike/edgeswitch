package za.co.edgeswitch.sidebar;

import ai.onnxruntime.*;
import java.io.*;
import java.util.*;

/** Local CPU-only, quantized sentence transformer. Session is opened only by explicit indexing/search. */
final class SemanticEncoder implements AutoCloseable {
    static final int DIM=384, LIMIT=128;
    private final OrtEnvironment environment;
    private final OrtSession session;
    private final SemanticWordpiece tokenizer;
    SemanticEncoder(File model,File vocabulary) throws Exception {
        tokenizer=new SemanticWordpiece(vocabulary);
        environment=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session=environment.createSession(model.getAbsolutePath(),options);
        }
    }
    float[] encode(String text) throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        long[] ids=tokenizer.tokens(text,LIMIT),mask=new long[ids.length],type=new long[ids.length];
        Arrays.fill(mask,1);
        try(OnnxTensor input=OnnxTensor.createTensor(environment,new long[][]{ids});
            OnnxTensor attention=OnnxTensor.createTensor(environment,new long[][]{mask});
            OnnxTensor tokenType=OnnxTensor.createTensor(environment,new long[][]{type})){
            Map<String,OnnxTensor> inputs=new HashMap<>();inputs.put("input_ids",input);
            inputs.put("attention_mask",attention);
            if(session.getInputNames().contains("token_type_ids"))inputs.put("token_type_ids",tokenType);
            try(OrtSession.Result result=session.run(inputs)){
                Object output=result.get(0).getValue();
                if(!(output instanceof float[][][]))throw new IOException("Unexpected encoder output");
                float[][] tokens=((float[][][])output)[0];float[] mean=new float[DIM];
                if(tokens.length!=ids.length||tokens[0].length!=DIM)throw new IOException("Embedding dimension mismatch");
                for(float[] t:tokens)for(int i=0;i<DIM;i++)mean[i]+=t[i]/tokens.length;
                SemanticVectorIndex.normalize(mean);
                return mean;
            }
        }
    }
    @Override public void close(){try{session.close();}catch(Exception ignored){}}
}
