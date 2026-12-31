#include <vulkan/vulkan.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>
#include <algorithm>
#define CK(x) do{VkResult r_=(x); if(r_){fprintf(stderr,"vk %d line %d\n",r_,__LINE__);exit(1);}}while(0)
typedef std::vector<uint8_t> Bytes;
static Bytes load(const std::string&p){FILE*f=fopen(p.c_str(),"rb");if(!f){fprintf(stderr,"no %s\n",p.c_str());exit(1);}fseek(f,0,SEEK_END);Bytes b(ftell(f));fseek(f,0,SEEK_SET);if(fread(b.data(),1,b.size(),f)!=b.size())exit(1);fclose(f);return b;}
static VkDevice dev; static VkPhysicalDevice pd;
static uint32_t memtype(uint32_t bits,VkMemoryPropertyFlags f){VkPhysicalDeviceMemoryProperties m;vkGetPhysicalDeviceMemoryProperties(pd,&m);for(uint32_t i=0;i<m.memoryTypeCount;i++)if((bits>>i&1)&&(m.memoryTypes[i].propertyFlags&f)==f)return i;exit(2);}
struct Buf{VkBuffer b;VkDeviceMemory m;void*p;};
static Buf buffer(size_t n,VkBufferUsageFlags u,const void*src){Buf r;VkBufferCreateInfo ci{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};ci.size=n;ci.usage=u;CK(vkCreateBuffer(dev,&ci,0,&r.b));VkMemoryRequirements q;vkGetBufferMemoryRequirements(dev,r.b,&q);VkMemoryAllocateInfo a{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};a.allocationSize=q.size;a.memoryTypeIndex=memtype(q.memoryTypeBits,6);CK(vkAllocateMemory(dev,&a,0,&r.m));vkBindBufferMemory(dev,r.b,r.m,0);vkMapMemory(dev,r.m,0,n,0,&r.p);if(src)memcpy(r.p,src,n);return r;}
struct Img{VkImage i;VkImageView v;};
static Img image(uint32_t w,uint32_t h,VkFormat fmt,uint32_t mips,VkSampleCountFlagBits s,VkImageUsageFlags u){Img r;VkImageCreateInfo ci{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};ci.imageType=VK_IMAGE_TYPE_2D;ci.format=fmt;ci.extent={w,h,1};ci.mipLevels=mips;ci.arrayLayers=1;ci.samples=s;ci.usage=u;CK(vkCreateImage(dev,&ci,0,&r.i));VkMemoryRequirements q;vkGetImageMemoryRequirements(dev,r.i,&q);VkMemoryAllocateInfo a{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};a.allocationSize=q.size;a.memoryTypeIndex=memtype(q.memoryTypeBits,0);VkDeviceMemory m;CK(vkAllocateMemory(dev,&a,0,&m));vkBindImageMemory(dev,r.i,m,0);VkImageViewCreateInfo vi{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};vi.image=r.i;vi.viewType=VK_IMAGE_VIEW_TYPE_2D;vi.format=fmt;vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,mips,0,1};CK(vkCreateImageView(dev,&vi,0,&r.v));return r;}
static void barrier(VkCommandBuffer c,VkImage i,VkImageLayout a,VkImageLayout b,uint32_t mips){VkImageMemoryBarrier m{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};m.oldLayout=a;m.newLayout=b;m.srcQueueFamilyIndex=m.dstQueueFamilyIndex=~0u;m.image=i;m.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,mips,0,1};m.srcAccessMask=VK_ACCESS_MEMORY_WRITE_BIT;m.dstAccessMask=VK_ACCESS_MEMORY_READ_BIT|VK_ACCESS_MEMORY_WRITE_BIT;vkCmdPipelineBarrier(c,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,0,0,0,0,0,1,&m);}
int main(){
  std::string dir="/tmp/work/grass/";
  char line[512]; FILE*t=fopen((dir+"d000.txt").c_str(),"r"); unsigned nidx=0,nvb=0; unsigned tex[2][7]={};
  while(fgets(line,sizeof line,t)){unsigned a[8]={};
    if(sscanf(line,"draw %u %u",a,a+1)==2)nidx=a[1];
    if(sscanf(line,"tex %u %u %u %u %u %u %u %u",a,a+1,a+2,a+3,a+4,a+5,a+6,a+7)==8&&a[0]<2){memcpy(tex[a[0]],a+1,28);}}
  Bytes regs=load(dir+"d000.regs"),vb=load(dir+"d000.vb"),ib=load(dir+"d000.ib");
  for(size_t i=0;i+3<vb.size();i+=4){std::swap(vb[i],vb[i+3]);std::swap(vb[i+1],vb[i+2]);}
  for(size_t i=0;i+1<ib.size();i+=2)std::swap(ib[i],ib[i+1]);
  VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};app.apiVersion=VK_API_VERSION_1_1;
  VkInstanceCreateInfo ic{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};ic.pApplicationInfo=&app;VkInstance in;CK(vkCreateInstance(&ic,0,&in));
  uint32_t n=1;vkEnumeratePhysicalDevices(in,&n,&pd);
  VkPhysicalDeviceFeatures feat{};feat.samplerAnisotropy=1;feat.textureCompressionBC=1;
  float pr=1;VkDeviceQueueCreateInfo qc{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};qc.queueCount=1;qc.pQueuePriorities=&pr;
  VkDeviceCreateInfo dc{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};dc.queueCreateInfoCount=1;dc.pQueueCreateInfos=&qc;dc.pEnabledFeatures=&feat;CK(vkCreateDevice(pd,&dc,0,&dev));
  VkQueue q;vkGetDeviceQueue(dev,0,0,&q);
  VkCommandPoolCreateInfo pc{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};VkCommandPool pool;CK(vkCreateCommandPool(dev,&pc,0,&pool));
  VkCommandBufferAllocateInfo ca{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};ca.commandPool=pool;ca.commandBufferCount=1;VkCommandBuffer cmd;CK(vkAllocateCommandBuffers(dev,&ca,&cmd));
  VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};vkBeginCommandBuffer(cmd,&bi);
  // textures: linear DXT1, 8-in-16 swapped
  Img T[2];
  for(int k=0;k<2;k++){unsigned*c=tex[k];uint32_t base=c[1]&0xFFFFF000,mipa=c[5]&0xFFFFF000,w=(c[2]&0x1FFF)+1,h=((c[2]>>13)&0x1FFF)+1,maxm=(c[4]>>6)&15,mips=std::min(maxm,5u)+1;
    auto name=[&](uint32_t a){char s[64];snprintf(s,64,"tex_%08x.bin",a);return dir+s;};
    Bytes b0=load(name(base)),bm=load(name(mipa)); Bytes all; std::vector<VkBufferImageCopy> cp; size_t mo=0;
    for(uint32_t L=0;L<mips;L++){uint32_t lw=std::max(w>>L,1u),lh=std::max(h>>L,1u),bw=(lw+3)/4,bh=(lh+3)/4;
      uint32_t pitch=L?(((lw/4)*8+255)&~255u):(((c[0]>>22)&0x1FF)*32/4*8);
      const Bytes&src=L?bm:b0; size_t off=L?mo:0; size_t at=all.size();
      for(uint32_t y=0;y<bh;y++)all.insert(all.end(),src.begin()+off+y*pitch,src.begin()+off+y*pitch+bw*8);
      if(L)mo+=(size_t(pitch)*((bh+31)&~31u)+4095)&~size_t(4095);
      VkBufferImageCopy r{};r.bufferOffset=at;r.imageSubresource={VK_IMAGE_ASPECT_COLOR_BIT,L,0,1};r.imageExtent={lw,lh,1};cp.push_back(r);}
    for(size_t i=0;i+1<all.size();i+=2)std::swap(all[i],all[i+1]);
    T[k]=image(w,h,VK_FORMAT_BC1_RGBA_UNORM_BLOCK,mips,VK_SAMPLE_COUNT_1_BIT,VK_IMAGE_USAGE_SAMPLED_BIT|VK_IMAGE_USAGE_TRANSFER_DST_BIT);
    Buf s=buffer(all.size(),VK_BUFFER_USAGE_TRANSFER_SRC_BIT,all.data());
    barrier(cmd,T[k].i,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,mips);
    vkCmdCopyBufferToImage(cmd,s.b,T[k].i,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,cp.size(),cp.data());
    barrier(cmd,T[k].i,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,mips);}
  const uint32_t W=1280,H=720; auto S=VK_SAMPLE_COUNT_4_BIT; auto F=VK_FORMAT_R8G8B8A8_UNORM;
  Img ms=image(W,H,F,1,S,VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT|VK_IMAGE_USAGE_TRANSIENT_ATTACHMENT_BIT),out=image(W,H,F,1,VK_SAMPLE_COUNT_1_BIT,VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT|VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
  VkAttachmentDescription at[2]={{0,F,S,VK_ATTACHMENT_LOAD_OP_CLEAR,VK_ATTACHMENT_STORE_OP_DONT_CARE,VK_ATTACHMENT_LOAD_OP_DONT_CARE,VK_ATTACHMENT_STORE_OP_DONT_CARE,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL},
    {0,F,VK_SAMPLE_COUNT_1_BIT,VK_ATTACHMENT_LOAD_OP_DONT_CARE,VK_ATTACHMENT_STORE_OP_STORE,VK_ATTACHMENT_LOAD_OP_DONT_CARE,VK_ATTACHMENT_STORE_OP_DONT_CARE,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL}};
  VkAttachmentReference cr{0,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL},rr{1,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
  VkSubpassDescription sp{};sp.colorAttachmentCount=1;sp.pColorAttachments=&cr;sp.pResolveAttachments=&rr;
  VkRenderPassCreateInfo rc{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};rc.attachmentCount=2;rc.pAttachments=at;rc.subpassCount=1;rc.pSubpasses=&sp;VkRenderPass rp;CK(vkCreateRenderPass(dev,&rc,0,&rp));
  VkImageView views[2]={ms.v,out.v};VkFramebufferCreateInfo fc{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};fc.renderPass=rp;fc.attachmentCount=2;fc.pAttachments=views;fc.width=W;fc.height=H;fc.layers=1;VkFramebuffer fb;CK(vkCreateFramebuffer(dev,&fc,0,&fb));
  VkDescriptorSetLayoutBinding lb[3]={{0,VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,1,17},{1,VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,1,16},{2,VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,1,16}};
  VkDescriptorSetLayoutCreateInfo lc{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};lc.bindingCount=3;lc.pBindings=lb;VkDescriptorSetLayout dl;CK(vkCreateDescriptorSetLayout(dev,&lc,0,&dl));
  VkPipelineLayoutCreateInfo plc{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};plc.setLayoutCount=1;plc.pSetLayouts=&dl;VkPipelineLayout pl;CK(vkCreatePipelineLayout(dev,&plc,0,&pl));
  auto mod=[&](const char*p){Bytes c=load(p);VkShaderModuleCreateInfo s{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};s.codeSize=c.size();s.pCode=(const uint32_t*)c.data();VkShaderModule m;CK(vkCreateShaderModule(dev,&s,0,&m));return m;};
  VkPipelineShaderStageCreateInfo st[2]={{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO},{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO}};st[0].stage=VK_SHADER_STAGE_VERTEX_BIT;st[0].module=mod("v.spv");st[0].pName="main";st[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT;st[1].module=mod("f.spv");st[1].pName="main";
  VkVertexInputBindingDescription vbd{0,40,VK_VERTEX_INPUT_RATE_VERTEX};VkVertexInputAttributeDescription va[3]={{0,0,VK_FORMAT_R32G32B32_SFLOAT,0},{1,0,VK_FORMAT_R32G32_SFLOAT,24},{2,0,VK_FORMAT_R32G32_SFLOAT,32}};
  VkPipelineVertexInputStateCreateInfo vi{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};vi.vertexBindingDescriptionCount=1;vi.pVertexBindingDescriptions=&vbd;vi.vertexAttributeDescriptionCount=3;vi.pVertexAttributeDescriptions=va;
  VkPipelineInputAssemblyStateCreateInfo ia{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};ia.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
  const float*rf=(const float*)regs.data();
  // D3D9 pixel centres (PA_SU_VTX_CNTL.pix_center = 0): half a pixel
  VkViewport vp{rf[0x2110]-rf[0x210F]+0.5f,rf[0x2112]-rf[0x2111]+0.5f,2*rf[0x210F],2*rf[0x2111],0,1};VkRect2D sc{{0,0},{W,H}};
  VkPipelineViewportStateCreateInfo vs{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};vs.viewportCount=1;vs.pViewports=&vp;vs.scissorCount=1;vs.pScissors=&sc;
  VkPipelineRasterizationStateCreateInfo rs{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};rs.cullMode=VK_CULL_MODE_BACK_BIT;rs.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;rs.lineWidth=1;
  VkPipelineMultisampleStateCreateInfo msi{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};msi.rasterizationSamples=S;
  VkPipelineColorBlendAttachmentState ba{};ba.colorWriteMask=7;VkPipelineColorBlendStateCreateInfo cb{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};cb.attachmentCount=1;cb.pAttachments=&ba;
  VkGraphicsPipelineCreateInfo gp{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};gp.stageCount=2;gp.pStages=st;gp.pVertexInputState=&vi;gp.pInputAssemblyState=&ia;gp.pViewportState=&vs;gp.pRasterizationState=&rs;gp.pMultisampleState=&msi;gp.pColorBlendState=&cb;gp.layout=pl;gp.renderPass=rp;VkPipeline pipe;CK(vkCreateGraphicsPipelines(dev,0,1,&gp,0,&pipe));
  Buf U=buffer(8192,VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,regs.data()+0x4000*4),V=buffer(vb.size(),VK_BUFFER_USAGE_VERTEX_BUFFER_BIT,vb.data()),I=buffer(ib.size(),VK_BUFFER_USAGE_INDEX_BUFFER_BIT,ib.data());
  VkSamplerCreateInfo si{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};si.magFilter=si.minFilter=VK_FILTER_LINEAR;si.mipmapMode=VK_SAMPLER_MIPMAP_MODE_LINEAR;si.anisotropyEnable=1;si.maxAnisotropy=4;si.maxLod=16;VkSampler smp;CK(vkCreateSampler(dev,&si,0,&smp));
  VkDescriptorPoolSize ps[2]={{VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,1},{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,2}};VkDescriptorPoolCreateInfo dpc{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};dpc.maxSets=1;dpc.poolSizeCount=2;dpc.pPoolSizes=ps;VkDescriptorPool dp;CK(vkCreateDescriptorPool(dev,&dpc,0,&dp));
  VkDescriptorSetAllocateInfo da{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};da.descriptorPool=dp;da.descriptorSetCount=1;da.pSetLayouts=&dl;VkDescriptorSet ds;CK(vkAllocateDescriptorSets(dev,&da,&ds));
  VkDescriptorBufferInfo dbi{U.b,0,8192};VkDescriptorImageInfo di[2]={{smp,T[0].v,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL},{smp,T[1].v,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL}};
  VkWriteDescriptorSet w[3]={{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET,0,ds,0,0,1,VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER,0,&dbi},{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET,0,ds,1,0,1,VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,&di[0]},{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET,0,ds,2,0,1,VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,&di[1]}};vkUpdateDescriptorSets(dev,3,w,0,0);
  VkClearValue cv{};VkRenderPassBeginInfo rb{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};rb.renderPass=rp;rb.framebuffer=fb;rb.renderArea=sc;rb.clearValueCount=1;rb.pClearValues=&cv;
  vkCmdBeginRenderPass(cmd,&rb,VK_SUBPASS_CONTENTS_INLINE);vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,pipe);vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,pl,0,1,&ds,0,0);VkDeviceSize z=0;vkCmdBindVertexBuffers(cmd,0,1,&V.b,&z);vkCmdBindIndexBuffer(cmd,I.b,0,VK_INDEX_TYPE_UINT16);vkCmdDrawIndexed(cmd,nidx,1,0,0,0);vkCmdEndRenderPass(cmd);
  Buf R=buffer(W*H*4,VK_BUFFER_USAGE_TRANSFER_DST_BIT,0);VkBufferImageCopy r{};r.imageSubresource={VK_IMAGE_ASPECT_COLOR_BIT,0,0,1};r.imageExtent={W,H,1};vkCmdCopyImageToBuffer(cmd,out.i,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,R.b,1,&r);
  vkEndCommandBuffer(cmd);VkSubmitInfo su{VK_STRUCTURE_TYPE_SUBMIT_INFO};su.commandBufferCount=1;su.pCommandBuffers=&cmd;CK(vkQueueSubmit(q,1,&su,0));CK(vkQueueWaitIdle(q));
  FILE*o=fopen("grass.ppm","wb");fprintf(o,"P6 %u %u 255\n",W,H);for(uint32_t i=0;i<W*H;i++)fwrite((uint8_t*)R.p+i*4,1,3,o);fclose(o);
  printf("ok indices %u\n",nidx);
}
